import request from '@/utils/request'

export function listMenus(params) {
  return request.get('/system/menus', { params })
}

export function getMenu(id) {
  return request.get(`/system/menus/${id}`)
}

export function addMenu(data) {
  return request.post('/system/menus', data)
}

export function updateMenu(id, data) {
  return request.put(`/system/menus/${id}`, data)
}

export function deleteMenu(id) {
  return request.delete(`/system/menus/${id}`)
}
