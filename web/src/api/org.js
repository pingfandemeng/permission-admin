import request from '@/utils/request'

export function deptTree() {
  return request.get('/system/depts')
}
export function deptOptions() {
  return request.get('/system/depts/options')
}
export function deptMembers(id) {
  return request.get(`/system/depts/${id}/members`)
}
export function addDept(data) {
  return request.post('/system/depts', data)
}
export function updateDept(id, data) {
  return request.put(`/system/depts/${id}`, data)
}
export function deleteDept(id) {
  return request.delete(`/system/depts/${id}`)
}
export function listPosts(params) {
  return request.get('/system/posts', { params })
}
export function postOptions() {
  return request.get('/system/posts/options')
}
export function addPost(data) {
  return request.post('/system/posts', data)
}
export function updatePost(id, data) {
  return request.put(`/system/posts/${id}`, data)
}
export function deletePost(id) {
  return request.delete(`/system/posts/${id}`)
}
export function getUserOrg(id) {
  return request.get(`/system/users/${id}/organization`)
}
export function saveUserOrg(id, data) {
  return request.put(`/system/users/${id}/organization`, data)
}
