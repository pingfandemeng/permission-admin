import request from '@/utils/request'

export function listConfigs(params) {
  return request.get('/system/configs', { params })
}
export function getConfig(id) {
  return request.get(`/system/configs/${id}`)
}
export function addConfig(data) {
  return request.post('/system/configs', data)
}
export function updateConfig(id, data) {
  return request.put(`/system/configs/${id}`, data)
}
export function deleteConfigs(ids) {
  return request.delete(`/system/configs/${ids}`)
}
