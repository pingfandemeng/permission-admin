import request from '@/utils/request'

// 管理端
export function listNotices(params) {
  return request.get('/system/notices', { params })
}
export function getNotice(id) {
  return request.get(`/system/notices/${id}`)
}
export function addNotice(data) {
  return request.post('/system/notices', data)
}
export function updateNotice(id, data) {
  return request.put(`/system/notices/${id}`, data)
}
export function deleteNotices(ids) {
  return request.delete(`/system/notices/${ids}`)
}

// 用户端
export function myNotices() {
  return request.get('/system/notices/my')
}
export function unreadNoticeCount() {
  return request.get('/system/notices/unread-count')
}
export function markNoticeRead(id) {
  return request.post(`/system/notices/${id}/read`)
}
export function markAllNoticesRead() {
  return request.post('/system/notices/read-all')
}
