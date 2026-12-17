import request from '@/utils/request'

// 字典类型
export function listDictTypes(params) {
  return request.get('/system/dict-types', { params })
}
export function dictTypeOptions() {
  return request.get('/system/dict-types/options')
}
export function getDictType(id) {
  return request.get(`/system/dict-types/${id}`)
}
export function addDictType(data) {
  return request.post('/system/dict-types', data)
}
export function updateDictType(id, data) {
  return request.put(`/system/dict-types/${id}`, data)
}
export function deleteDictType(id) {
  return request.delete(`/system/dict-types/${id}`)
}

// 字典数据
export function listDictData(params) {
  return request.get('/system/dict-data', { params })
}
export function getDictData(id) {
  return request.get(`/system/dict-data/${id}`)
}
export function addDictData(data) {
  return request.post('/system/dict-data', data)
}
export function updateDictData(id, data) {
  return request.put(`/system/dict-data/${id}`, data)
}
export function deleteDictData(ids) {
  return request.delete(`/system/dict-data/${ids}`)
}
// 按类型取字典项（登录即可调用，用于下拉框）
export function dictDataByType(dictType) {
  return request.get(`/system/dict-data/type/${dictType}`)
}
