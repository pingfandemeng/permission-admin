/**
 * 国密传输层（纯函数，不依赖 axios 实例 / Element Plus / Pinia）：
 * - applyCryptoToRequest()：请求体加密 + Token 加密 + 请求 HMAC 签名，写入 X-Crypto-* 头
 * - decryptResponseEnvelope()：验签 → nonce 去重 → 解密，返回原 R 对象
 * - applyPlainTokenHeaders()：明文兼容模式下的 Token 头
 * request.js 只负责 axios 拦截器编排、握手调度、重试与 UI 提示。
 */
import axios from 'axios'
import { rememberResponseNonce } from '@/utils/cryptoSession'
import {
  ALGORITHM,
  PROTOCOL_VERSION,
  SM3_EMPTY_HEX,
  utf8ToBytes,
  bytesToUtf8,
  bytesToHex,
  bytesToBase64,
  base64ToBytes,
  randomBytes,
  concatBytes,
  sm4CbcEncrypt,
  sm4CbcDecrypt,
  sm3Hex,
  hmacSm3Hex,
  constantTimeEqualHex,
  buildRequestCanonical,
  buildResponseCanonical
} from '@/utils/crypto'

export const CRYPTO_HEADERS = [
  'X-Crypto-Version',
  'X-Crypto-Session',
  'X-Crypto-Timestamp',
  'X-Crypto-Nonce',
  'X-Crypto-Sign',
  'X-Crypto-Alg',
  'X-Crypto-Auth'
]

// axios 1.x headers 是 AxiosHeaders（有 get/set/delete）；这里兼容普通对象
export function setHeader(headers, name, value) {
  if (!headers) return
  if (typeof headers.set === 'function') headers.set(name, value)
  else headers[name] = value
}

export function delHeader(headers, name) {
  if (!headers) return
  if (typeof headers.delete === 'function') headers.delete(name)
  else delete headers[name]
}

export function getHeader(headers, name) {
  if (!headers) return undefined
  if (typeof headers.get === 'function') return headers.get(name)
  return headers[name]
}

/** 清掉可能残留的加密头（重试时重建） */
export function clearCryptoHeaders(headers) {
  CRYPTO_HEADERS.forEach((name) => delHeader(headers, name))
}

/** 明文兼容模式：Authorization + X-Token */
export function applyPlainTokenHeaders(headers, token) {
  if (token) {
    setHeader(headers, 'Authorization', 'Bearer ' + token)
    setHeader(headers, 'X-Token', token)
  }
}

/** 是否为加密信封响应（{iv, ciphertext} 且无 code 字段） */
export function isEnvelope(data) {
  return (
    data &&
    typeof data === 'object' &&
    typeof data.iv === 'string' &&
    typeof data.ciphertext === 'string' &&
    typeof data.code === 'undefined'
  )
}

/**
 * 对请求应用加密协议（原地修改 config.data / config.headers）：
 * 1) 有 body 时 SM4-CBC 加密为 {iv, ciphertext} 信封
 * 2) encryptToken 模式下 Token 走 X-Crypto-Auth，否则保留明文 Token 头
 * 3) 生成时间戳（服务端时钟校正）+ nonce，按 canonical 计算 HMAC 签名
 * @param config axios 请求配置
 * @param session cryptoSession.ensureSession() 返回的会话
 * @param token 当前 JWT（未登录传 null）
 * @param tokenEncryptionEnabled 握手协商的是否加密 Token（session.encryptToken）
 */
export function applyCryptoToRequest(config, session, token, tokenEncryptionEnabled) {
  const headers = config.headers

  // 1) 请求体加密（有 body 时）
  let ivBase64 = ''
  let ciphertextDigest = SM3_EMPTY_HEX
  if (config.data !== undefined && config.data !== null && config.data !== '') {
    const plainBytes = utf8ToBytes(typeof config.data === 'string' ? config.data : JSON.stringify(config.data))
    const iv = randomBytes(16)
    const cipher = sm4CbcEncrypt(plainBytes, session.encKey, iv)
    ivBase64 = bytesToBase64(iv)
    config.data = { iv: ivBase64, ciphertext: bytesToBase64(cipher) }
    ciphertextDigest = sm3Hex(cipher)
  }

  // 2) Token：加密模式走 X-Crypto-Auth（SM4-CBC），否则保持原明文头
  let authDigest = '-'
  delHeader(headers, 'Authorization')
  delHeader(headers, 'X-Token')
  if (token) {
    if (tokenEncryptionEnabled) {
      const tokenBytes = utf8ToBytes(token)
      const iv = randomBytes(16)
      const cipher = sm4CbcEncrypt(tokenBytes, session.encKey, iv)
      const authBytes = concatBytes(iv, cipher)
      setHeader(headers, 'X-Crypto-Auth', bytesToBase64(authBytes))
      authDigest = sm3Hex(authBytes)
    } else {
      applyPlainTokenHeaders(headers, token)
    }
  }

  // 3) 时间戳（用服务端时钟偏移校正）+ nonce
  const timestamp = String(Date.now() + (session.clockOffset || 0))
  const nonce = bytesToHex(randomBytes(16))

  // 4) 用 axios.getUri 得到与实际发送完全一致的 path + raw query
  const uri = axios.getUri({
    baseURL: config.baseURL,
    url: config.url,
    params: config.params,
    paramsSerializer: config.paramsSerializer
  })
  const qIdx = uri.indexOf('?')
  const path = qIdx >= 0 ? uri.slice(0, qIdx) : uri
  const rawQuery = qIdx >= 0 ? uri.slice(qIdx + 1) : ''

  const canonical = buildRequestCanonical({
    method: config.method,
    path,
    rawQuery,
    sessionId: session.sessionId,
    timestamp,
    nonce,
    ivBase64,
    ciphertextDigest,
    authDigest
  })
  const sign = hmacSm3Hex(session.macKey, utf8ToBytes(canonical))

  setHeader(headers, 'X-Crypto-Version', PROTOCOL_VERSION)
  setHeader(headers, 'X-Crypto-Session', session.sessionId)
  setHeader(headers, 'X-Crypto-Timestamp', timestamp)
  setHeader(headers, 'X-Crypto-Nonce', nonce)
  setHeader(headers, 'X-Crypto-Sign', sign)
  setHeader(headers, 'X-Crypto-Alg', ALGORITHM)
}

/**
 * 验签 → 去重 → 解密加密信封响应，返回原 R 对象；任何校验失败抛 Error（带用户可读信息）。
 * @param response axios 响应（含 data 与 headers）
 * @param session 当前会话
 */
export function decryptResponseEnvelope(response, session) {
  const data = response.data
  const headers = response.headers || {}
  const sessionId = getHeader(headers, 'x-crypto-session')
  const sign = getHeader(headers, 'x-crypto-sign')
  const timestamp = getHeader(headers, 'x-crypto-timestamp')
  const nonce = getHeader(headers, 'x-crypto-nonce')

  if (!session || !sessionId || sessionId !== session.sessionId) {
    throw new Error('安全会话不匹配，请刷新页面重试')
  }
  if (!timestamp || Math.abs(Number(timestamp) - (Date.now() + (session.clockOffset || 0))) > 300 * 1000) {
    throw new Error('响应时间戳校验失败')
  }
  let cipherBytes
  let ivBytes
  try {
    cipherBytes = base64ToBytes(data.ciphertext)
    ivBytes = base64ToBytes(data.iv)
  } catch (e) {
    throw new Error('响应数据格式错误')
  }
  if (ivBytes.length !== 16 || cipherBytes.length === 0 || cipherBytes.length % 16 !== 0) {
    throw new Error('响应数据格式错误')
  }
  const ciphertextDigest = sm3Hex(cipherBytes)
  const canonical = buildResponseCanonical({
    status: response.status,
    sessionId,
    timestamp,
    nonce,
    ivBase64: data.iv,
    ciphertextDigest
  })
  const expected = hmacSm3Hex(session.macKey, utf8ToBytes(canonical))
  if (!sign || !constantTimeEqualHex(expected, sign)) {
    throw new Error('响应签名校验失败')
  }
  if (!nonce || !rememberResponseNonce(nonce)) {
    throw new Error('检测到重复响应，请刷新页面重试')
  }
  let plain
  try {
    plain = sm4CbcDecrypt(cipherBytes, session.encKey, ivBytes)
  } catch (e) {
    throw new Error('响应解密失败')
  }
  try {
    return JSON.parse(bytesToUtf8(plain))
  } catch (e) {
    throw new Error('响应内容解析失败')
  }
}
