import request from '@/utils/request'

// 登录
export function login(data) {
  return request.post('/auth/login', data)
}

// 登出
export function logout() {
  return request.post('/auth/logout')
}

// 图形验证码
export function getCaptcha() {
  return request.get('/auth/captcha')
}

// 当前用户信息（资料+角色+权限+菜单树）
export function getMe() {
  return request.get('/auth/me')
}
