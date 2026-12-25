import axios from 'axios'
import { ElMessage } from 'element-plus'
import { useUserStore } from '@/store/user'
import router, { resetDynamicRoutes } from '@/router'
import { ensureSession, invalidateSession, getSession } from '@/utils/cryptoSession'
import {
  clearCryptoHeaders,
  applyPlainTokenHeaders,
  applyCryptoToRequest,
  decryptResponseEnvelope,
  isEnvelope
} from '@/utils/cryptoTransport'

const request = axios.create({
  baseURL: '/api',
  timeout: 15000
})

/** 明文兼容 / skipCrypto 请求：带上 Token 头 */
function applyPlainToken(config) {
  const userStore = useUserStore()
  applyPlainTokenHeaders(config.headers, userStore.token)
  return config
}

// ---------------- 请求拦截：握手 + 体加密 + Token 加密 + HMAC ----------------
request.interceptors.request.use(async (config) => {
  // 保存原始业务数据，供 5002/5001/5003 重试时重新加密
  config._rawData = config.data

  // 清掉可能残留的加密头（重试时重建）
  clearCryptoHeaders(config.headers)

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
  applyCryptoToRequest(config, session, userStore.token, !!session.encryptToken)
  return config
})

// ---------------- 响应处理 ----------------

/** 解出 R 对象：加密信封先验签解密；明文 R 原样返回；其它返回 null */
function resolveR(response) {
  let r = response.data
  if (isEnvelope(r)) {
    r = decryptResponseEnvelope(response, getSession())
  }
  if (r && typeof r === 'object' && typeof r.code !== 'undefined') {
    return r
  }
  // /error 明文 HTML 等非 R 响应
  return null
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
    try {
      const r = resolveR(response)
      if (r) return handleR(r, response)
      return response.data
    } catch (e) {
      ElMessage.error(e.message || '响应校验失败')
      return Promise.reject(e)
    }
  },
  (error) => {
    const response = error && error.response
    if (response) {
      try {
        // 明文 R（如 CryptoFilter 的 5002/5005、握手 400）走统一处理；/error 明文 HTML 不进入
        const r = resolveR(response)
        if (r) return handleR(r, response)
      } catch (e) {
        ElMessage.error(e.message || '响应校验失败')
        return Promise.reject(e)
      }
    }
    ElMessage.error((error && error.message) || '网络异常')
    return Promise.reject(error)
  }
)

export default request
