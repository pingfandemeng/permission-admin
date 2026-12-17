import request from '@/utils/request'

// 在线会话列表
export function listOnlineUsers() {
  return request.get('/system/online')
}
// 强制下线
export function forceLogout(tokenId) {
  return request.delete(`/system/online/${tokenId}`)
}
