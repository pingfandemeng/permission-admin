import request from '@/utils/request'

export function listRoles(params) {
  return request.get('/system/roles', { params })
}

export function getRole(id) {
  return request.get(`/system/roles/${id}`)
}

export function addRole(data) {
  return request.post('/system/roles', data)
}

export function updateRole(id, data) {
  return request.put(`/system/roles/${id}`, data)
}

export function deleteRoles(ids) {
  return request.delete(`/system/roles/${ids}`)
}

export function getRoleMenus(id) {
  return request.get(`/system/roles/${id}/menus`)
}

export function assignRoleMenus(id, menuIds) {
  return request.put(`/system/roles/${id}/menus`, { menuIds })
}
