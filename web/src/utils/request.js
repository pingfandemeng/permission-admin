import axios from 'axios'
import { ElMessage } from 'element-plus'
import { useUserStore } from '@/store/user'
import router, { resetDynamicRoutes } from '@/router'
import {
  ensureSession,
  invalidateSession,
  getSession,
  rememberResponseNonce
} from '@/utils/cryptoSession'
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

const request = axios.create({
  baseURL: '/api',
  timeout: 15000
})

const CRYPTO_HEADERS = [
  'X-Crypto-Version',
  'X-Crypto-Session',
  'X-Crypto-Timestamp',
  'X-Crypto-Nonce',
  'X-Crypto-Sign',
  'X-Crypto-Alg',
  'X-Crypto-Auth'
]

// axios 1.x headers 是 AxiosHeaders（有 get/set/delete）；这里兼容普通对象
function setHeader(headers, name, value) {
  if (!headers) return
  if (typeof headers.set === 'function') headers.set(name, value)
  else headers[name] = value
}

function delHeader(headers, name) {
  if (!headers) return
  if (typeof headers.delete === 'function') headers.delete(name)
  else delete headers[name]
}

function getHeader(headers, name) {
  if (!headers) return undefined
  if (typeof headers.get === 'function') return headers.get(name)
  return headers[name]
}

function applyPlainToken(config) {
  const userStore = useUserStore()
  const headers = config.headers
  if (userStore.token) {
    setHeader(headers, 'Authorization', 'Bearer ' + userStore.token)
    setHeader(headers, 'X-Token', userStore.token)
  }
  return config
}

// ---------------- 请求拦截：握手 + 体加密 + Token 加密 + HMAC ----------------
request.interceptors.request.use(async (config) => {
  // 保存原始业务数据，供 5002/5001/5003 重试时重新加密
  config._rawData = config.data

  const headers = config.headers
  // 清掉可能残留的加密头（重试时重建）
  CRYPTO_HEADERS.forEach((name) => delHeader(headers, name))

  if (config.skipCrypto) {
    return applyPlainToken(config)
  }

  let session
  try {
    session = await ensureSession()
  } catch (e) {
    const msg = (e && e.message) || '安全握手失败'
    ElMessage.error(msg)
    throw e
  }
  if (!session) {
    // 服务端关闭加密（mode=off / 密钥未配置）：明文兼容
    return applyPlainToken(config)
  }

  const userStore = useUserStore()
  userStore.setTokenEncryptionEnabled(!!session.encryptToken)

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
  if (userStore.token) {
    if (session.encryptToken) {
      const tokenBytes = utf8ToBytes(userStore.token)
      const iv = randomBytes(16)
      const cipher = sm4CbcEncrypt(tokenBytes, session.encKey, iv)
      const authBytes = concatBytes(iv, cipher)
      setHeader(headers, 'X-Crypto-Auth', bytesToBase64(authBytes))
      authDigest = sm3Hex(authBytes)
    } else {
      applyPlainToken(config)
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
  return config
})

// ---------------- 响应处理 ----------------

function isEnvelope(data) {
  return (
    data &&
    typeof data === 'object' &&
    typeof data.iv === 'string' &&
    typeof data.ciphertext === 'string' &&
    typeof data.code === 'undefined'
  )
}

/** 验签 → 去重 → 解密 → 返回原 R 对象；失败抛错 */
function decryptEnvelope(response) {
  const data = response.data
  const headers = response.headers || {}
  const sessionId = getHeader(headers, 'x-crypto-session')
  const sign = getHeader(headers, 'x-crypto-sign')
  const timestamp = getHeader(headers, 'x-crypto-timestamp')
  const nonce = getHeader(headers, 'x-crypto-nonce')

  const session = getSession()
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

function handleUnauthorized() {
  const userStore = useUserStore()
  userStore.clearSession()
  resetDynamicRoutes()
  if (router.currentRoute.value.path !== '/login') {
    router.push({ path: '/login', query: { redirect: router.currentRoute.value.fullPath } })
  }
}

const RETRYABLE_CRYPTO_CODES = [5001, 5002, 5003]

/** 统一处理 R：成功解包、加密错误重试、401/403/429 与业务错误提示 */
function handleR(r, response) {
  const config = response.config || {}

  if (r && RETRYABLE_CRYPTO_CODES.includes(r.code)) {
    if (!config._cryptoRetried) {
      // 会话/时间戳/握手失效：清会话 → 重新握手 → 还原原始 body → 重试一次
      invalidateSession()
      config._cryptoRetried = true
      config.data = config._rawData
      return request(config)
    }
    const msg = r.code === 5002 ? '安全会话已失效，请刷新页面重试' : (r.msg || '安全校验失败')
    ElMessage.error(msg)
    return Promise.reject(new Error(msg))
  }

  if (r && typeof r.code !== 'undefined') {
    if (r.code === 200) {
      return r.data
    }
    if (r.code === 401) {
      handleUnauthorized()
      return Promise.reject(new Error(r.msg || '未登录'))
    }
    if (r.code === 403) {
      ElMessage.error(r.msg || '无权限访问')
      return Promise.reject(new Error(r.msg || '无权限访问'))
    }
    if (r.code === 429) {
      ElMessage.warning(r.msg || '操作过于频繁，请稍后再试')
      return Promise.reject(new Error(r.msg || '操作过于频繁'))
    }
    ElMessage.error(r.msg || '请求失败')
    return Promise.reject(new Error(r.msg || '请求失败'))
  }

  return r
}

request.interceptors.response.use(
  (response) => {
    let r = response.data
    if (isEnvelope(r)) {
      try {
        r = decryptEnvelope(response)
      } catch (e) {
        ElMessage.error(e.message || '响应校验失败')
        return Promise.reject(e)
      }
    }
    return handleR(r, response)
  },
  (error) => {
    const response = error && error.response
    if (response) {
      let r = response.data
      if (isEnvelope(r)) {
        try {
          r = decryptEnvelope(response)
        } catch (e) {
          ElMessage.error(e.message || '响应校验失败')
          return Promise.reject(e)
        }
      }
      // 明文 R（如 CryptoFilter 的 5002/5005、握手 400）走统一处理；/error 明文 HTML 不进入
      if (r && typeof r === 'object' && typeof r.code !== 'undefined') {
        return handleR(r, response)
      }
    }
    ElMessage.error((error && error.message) || '网络异常')
    return Promise.reject(error)
  }
)

export default request
