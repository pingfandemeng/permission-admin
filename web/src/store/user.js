import { defineStore } from 'pinia'
import { ref } from 'vue'
import { invalidateSession } from '@/utils/cryptoSession'

const TOKEN_KEY = 'permission_admin_token'
const COOKIE_NAME = 'pm_token'

// 同步 Token 到同源 Cookie：仅用于兼容会覆盖 Authorization 头的网关环境；
// 开启 Token 加密传输（X-Crypto-Auth）后不再写明文 Cookie，并清掉历史残留。
function syncTokenCookie(value) {
  if (value) {
    document.cookie = `${COOKIE_NAME}=${encodeURIComponent(value)}; path=/; SameSite=Lax`
  } else {
    document.cookie = `${COOKIE_NAME}=; path=/; expires=Thu, 01 Jan 1970 00:00:00 GMT`
  }
}

export const useUserStore = defineStore('user', () => {
  const token = ref(localStorage.getItem(TOKEN_KEY) || '')
  const userInfo = ref({})
  const roles = ref([])
  const permissions = ref([])
  const menus = ref([])

  // 是否处于 Token 加密传输模式（由握手响应 encryptToken 决定，内存态）
  const tokenEncryptionEnabled = ref(false)

  // 首次登录 / 被重置密码后是否必须改密（admin 永远为 false，由后端控制）
  const needChangePwd = ref(false)
  const needChangePwdTip = ref('')
  // 仅保存在内存中，用于强制改密时提交原密码，刷新即失效
  const lastLoginPassword = ref('')

  function setNeedChangePwd(flag, tip = '') {
    needChangePwd.value = !!flag
    needChangePwdTip.value = tip || ''
  }

  /** 由请求拦截器在握手后调用：同步 Token 加密模式，并在开启时清理明文 Cookie */
  function setTokenEncryptionEnabled(enabled) {
    const flag = !!enabled
    if (tokenEncryptionEnabled.value === flag) return
    tokenEncryptionEnabled.value = flag
    if (flag) {
      syncTokenCookie('')
    } else if (token.value) {
      syncTokenCookie(token.value)
    }
  }

  function setToken(value) {
    token.value = value
    localStorage.setItem(TOKEN_KEY, value)
    if (tokenEncryptionEnabled.value) {
      syncTokenCookie('')
    } else {
      syncTokenCookie(value)
    }
  }

  function setSession(data) {
    userInfo.value = data.user || {}
    roles.value = data.roles || []
    permissions.value = data.permissions || []
    menus.value = data.menus || []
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
    invalidateSession()
  }

  /** 是否拥有权限：超管通配 *:*:*；支持传单个或多个权限（满足任一） */
  function hasPerm(perm) {
    const perms = permissions.value || []
    if (perms.includes('*:*:*')) return true
    if (Array.isArray(perm)) return perm.some((p) => perms.includes(p))
    return perms.includes(perm)
  }

  return {
    token, userInfo, roles, permissions, menus, tokenEncryptionEnabled,
    needChangePwd, needChangePwdTip, lastLoginPassword,
    setToken, setSession, clearSession, hasPerm, setNeedChangePwd, setTokenEncryptionEnabled
  }
})
