import axios from 'axios'
import { ElMessage } from 'element-plus'
import { useUserStore } from '@/store/user'
import router from '@/router'

const request = axios.create({
  baseURL: '/api',
  timeout: 15000
})

// 请求拦截：带 Token
request.interceptors.request.use((config) => {
  const userStore = useUserStore()
  if (userStore.token) {
    config.headers.Authorization = `Bearer ${userStore.token}`
    config.headers['X-Token'] = userStore.token
  }
  return config
})

// 响应拦截：解包 R{code,msg,data}，统一处理 401/403
request.interceptors.response.use(
  (response) => {
    const res = response.data
    if (res && typeof res.code !== 'undefined') {
      if (res.code === 200) {
        return res.data
      }
      if (res.code === 401) {
        handleUnauthorized()
        return Promise.reject(new Error(res.msg || '未登录'))
      }
      if (res.code === 403) {
        ElMessage.error(res.msg || '无权限访问')
        return Promise.reject(new Error(res.msg || '无权限访问'))
      }
      if (res.code === 429) {
        ElMessage.warning(res.msg || '操作过于频繁，请稍后再试')
        return Promise.reject(new Error(res.msg || '操作过于频繁'))
      }
      ElMessage.error(res.msg || '请求失败')
      return Promise.reject(new Error(res.msg || '请求失败'))
    }
    return res
  },
  (error) => {
    const status = error.response?.status
    const msg = error.response?.data?.msg
    if (status === 401) {
      handleUnauthorized()
    } else if (status === 403) {
      ElMessage.error(msg || '无权限访问')
    } else if (status === 429) {
      ElMessage.warning(msg || '操作过于频繁，请稍后再试')
    } else {
      ElMessage.error(msg || error.message || '网络异常')
    }
    return Promise.reject(error)
  }
)

function handleUnauthorized() {
  const userStore = useUserStore()
  userStore.clearSession()
  if (router.currentRoute.value.path !== '/login') {
    router.push({ path: '/login', query: { redirect: router.currentRoute.value.fullPath } })
  }
}

export default request
