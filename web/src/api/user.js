import request from '@/utils/request'

export function listUsers(params) {
  return request.get('/system/users', { params })
}

export function getUser(id) {
  return request.get(`/system/users/${id}`)
}

export function addUser(data) {
  return request.post('/system/users', data)
}

export function updateUser(id, data) {
  return request.put(`/system/users/${id}`, data)
}

export function deleteUsers(ids) {
  return request.delete(`/system/users/${ids}`)
}

export function updateUserStatus(id, status) {
  return request.put(`/system/users/${id}/status`, { status })
}

export function resetUserPassword(id, password) {
  return request.put(`/system/users/${id}/password`, { password })
}

export function assignUserRoles(id, roleIds) {
  return request.put(`/system/users/${id}/roles`, { roleIds })
}

export function listRoleOptions() {
  return request.get('/system/roles/options')
}

export function unlockUser(id) {
  return request.put(`/system/users/${id}/unlock`)
}
