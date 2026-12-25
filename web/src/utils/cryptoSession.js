/**
 * 国密会话管理（仅内存，不写 localStorage/sessionStorage）：
 * - ensureSession()：单飞 Promise，避免并发请求重复握手；接近过期（30s）自动重新握手
 * - invalidateSession()：会话失效（5002 等）时清空，下次请求自动重新握手
 * - rememberResponseNonce()：响应 nonce 内存去重（10 分钟）
 */
import { getSignPublicKey, CRYPTO_ALLOW_UNPINNED } from '@/config/crypto'
import { getHandshakeInit, submitHandshake } from '@/api/crypto'
import {
  utf8ToBytes,
  randomBytes,
  bytesToHex,
  sm2EncryptHex,
  sm2Verify,
  deriveKeys,
  buildHandshakeCanonical,
  buildSessionCanonical
} from '@/utils/crypto'

let session = null
let handshakeInFlight = null
let serverEnabled = null

const responseNonces = new Map()
const NONCE_TTL_MS = 10 * 60 * 1000
// 安全阀：防止极端流量下 Map 无界增长（正常流量 10 分钟窗口远达不到该量级）
const MAX_NONCES = 10000
const SWEEP_INTERVAL_MS = 60 * 1000
let lastSweepAt = 0

export function getSession() {
  return session
}

export function invalidateSession() {
  session = null
}

/** 服务端是否关闭了加密（mode=off 或未配置密钥） */
export function isServerCryptoDisabled() {
  return serverEnabled === false
}

/** 过期清扫：至多每分钟一次，避免每个响应都全量遍历 Map；但超限时不受节流限制 */
function sweepExpiredNonces(now) {
  // Array.from 快照遍历，边遍历边删更安全（Map 迭代器删除行为受引擎影响）
  if (now - lastSweepAt >= SWEEP_INTERVAL_MS) {
    lastSweepAt = now
    for (const [key, ts] of Array.from(responseNonces)) {
      if (now - ts > NONCE_TTL_MS) {
        responseNonces.delete(key)
      }
    }
  }
  // Map 按插入序遍历：超限时从最旧开始丢弃
  while (responseNonces.size > MAX_NONCES) {
    const oldest = responseNonces.keys().next().value
    responseNonces.delete(oldest)
  }
}

/** 响应 nonce 去重：首次出现返回 true；10 分钟内重复返回 false */
export function rememberResponseNonce(nonce) {
  const now = Date.now()
  sweepExpiredNonces(now)
  if (responseNonces.has(nonce)) {
    return false
  }
  responseNonces.set(nonce, now)
  return true
}

/**
 * 确保存在可用会话。返回 null 表示服务端未启用加密（走明文兼容）。
 */
export function ensureSession(force = false) {
  if (force) {
    session = null
  }
  if (session && Date.now() < session.expiresAt - 30000) {
    return Promise.resolve(session)
  }
  if (!handshakeInFlight) {
    handshakeInFlight = doHandshake().finally(() => {
      handshakeInFlight = null
    })
  }
  return handshakeInFlight
}

async function doHandshake() {
  const initResp = await getHandshakeInit()
  const initBody = initResp.data
  if (!initBody || initBody.code !== 200) {
    throw new Error((initBody && initBody.msg) || '安全握手初始化失败')
  }
  const init = initBody.data || {}
  if (init.enabled === false) {
    serverEnabled = false
    return null
  }
  serverEnabled = true

  const signPub = getSignPublicKey(init.signKeyId)
  if (!signPub) {
    if (!CRYPTO_ALLOW_UNPINNED) {
      throw new Error('安全配置缺失：未配置握手验签公钥，无法建立加密会话')
    }
    console.warn('[crypto] 开发模式未配置验签公钥，已跳过握手验签:', init.signKeyId)
  }
  if (signPub) {
    const canonical = buildHandshakeCanonical(init)
    if (!sm2Verify(utf8ToBytes(canonical), init.signature, signPub)) {
      throw new Error('安全握手校验失败：服务端签名无效')
    }
  }

  // 生成 32 字节随机 masterKey，用服务端 SM2 公钥加密（C1C3C2，含 04 前缀 hex）
  const masterKey = randomBytes(32)
  const encryptedMasterKey = sm2EncryptHex(masterKey, init.serverPublicKey)
  const clientNonce = bytesToHex(randomBytes(16))
  const clockOffsetInit = Number(init.serverTime) - Date.now()
  const clientTime = Date.now() + clockOffsetInit

  let submitResp
  try {
    submitResp = await submitHandshake({
      handshakeId: init.handshakeId,
      encryptedMasterKey,
      clientNonce,
      clientTime
    })
  } catch (e) {
    const data = e && e.response && e.response.data
    throw new Error((data && data.msg) || '安全握手失败')
  }
  const submitBody = submitResp.data
  if (!submitBody || submitBody.code !== 200) {
    throw new Error((submitBody && submitBody.msg) || '安全握手失败')
  }
  const data = submitBody.data || {}
  if (signPub) {
    const canonical = buildSessionCanonical(data)
    if (!sm2Verify(utf8ToBytes(canonical), data.signature, signPub)) {
      throw new Error('安全会话校验失败：服务端签名无效')
    }
  }

  const { encKey, macKey } = deriveKeys(masterKey, data.sessionId)
  session = {
    sessionId: data.sessionId,
    encKey,
    macKey,
    signKeyId: init.signKeyId,
    encryptToken: !!data.encryptToken,
    expiresAt: Number(data.serverTime) + Number(data.expiresIn) * 1000,
    // 用服务端时间校正本机时钟偏移：后续时间戳 = Date.now() + clockOffset
    clockOffset: Number(data.serverTime) - Date.now()
  }
  return session
}
