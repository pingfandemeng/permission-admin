import { defineStore } from 'pinia'
import { ref } from 'vue'

const TOKEN_KEY = 'permission_admin_token'
const COOKIE_NAME = 'pm_token'

// 同步 Token 到同源 Cookie：仅用于兼容会覆盖 Authorization 头的网关环境
function syncTokenCookie(value) {
  if (value) {
    document.cookie = `${COOKIE_NAME}=${encodeURIComponent(value)}; path=/; SameSite=Lax`
  } else {
    document.cookie = `${COOKIE_NAME}=; path=/; expires=Thu, 01 Jan 1970 00:00:00 GMT`
  }
}

export const useUserStore = defineStore('user', () => {
  const token = ref(localStorage.getItem(TOKEN_KEY) || '')
  syncTokenCookie(token.value)
  const userInfo = ref({})
  const roles = ref([])
  const permissions = ref([])
  const menus = ref([])

  // 首次登录 / 被重置密码后是否必须改密（admin 永远为 false，由后端控制）
  const needChangePwd = ref(false)
  const needChangePwdTip = ref('')
  // 仅保存在内存中，用于强制改密时提交原密码，刷新即失效
  const lastLoginPassword = ref('')

  function setNeedChangePwd(flag, tip = '') {
    needChangePwd.value = !!flag
    needChangePwdTip.value = tip || ''
  }

  function setToken(value) {
    token.value = value
    localStorage.setItem(TOKEN_KEY, value)
    syncTokenCookie(value)
  }

  function setSession(data) {
    userInfo.value = data.user || {}
    roles.value = data.roles || []
    permissions.value = data.permissions || []
    menus.value = data.menus || []
    setNeedChangePwd(!!data.needChangePwd, data.needChangePwd ? '请先修改初始密码' : '')
  }

  function clearSession() {
    token.value = ''
    userInfo.value = {}
    roles.value = []
    permissions.value = []
    menus.value = []
    needChangePwd.value = false
    needChangePwdTip.value = ''
    lastLoginPassword.value = ''
    localStorage.removeItem(TOKEN_KEY)
    syncTokenCookie('')
  }

  /** 是否拥有权限：超管通配 *:*:*；支持传单个或多个权限（满足任一） */
  function hasPerm(perm) {
    const perms = permissions.value || []
    if (perms.includes('*:*:*')) return true
    if (Array.isArray(perm)) return perm.some((p) => perms.includes(p))
    return perms.includes(perm)
  }

  return {
    token, userInfo, roles, permissions, menus,
    needChangePwd, needChangePwdTip, lastLoginPassword,
    setToken, setSession, clearSession, hasPerm, setNeedChangePwd
  }
})
