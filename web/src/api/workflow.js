import request from '@/utils/request'

export function wfSummary() {
  return request.get('/workflow/summary')
}
export function startableDefinitions() {
  return request.get('/workflow/definitions/startable')
}
export function startForm(id) {
  return request.get(`/workflow/definitions/${id}/start-form`)
}
export function startInstance(data) {
  return request.post('/workflow/instances', data)
}
export function todoTasks(params) {
  return request.get('/workflow/tasks/todo', { params })
}
export function doneTasks(params) {
  return request.get('/workflow/tasks/done', { params })
}
export function approveTask(id, data) {
  return request.post(`/workflow/tasks/${id}/approve`, data)
}
export function rejectTask(id, data) {
  return request.post(`/workflow/tasks/${id}/reject`, data)
}
export function myInstances(params) {
  return request.get('/workflow/instances/mine', { params })
}
export function instanceDetail(id) {
  return request.get(`/workflow/instances/${id}`)
}
export function withdrawInstance(id, data) {
  return request.post(`/workflow/instances/${id}/withdraw`, data || {})
}
export function myCc(params) {
  return request.get('/workflow/cc/mine', { params })
}
export function readCc(id) {
  return request.post(`/workflow/cc/${id}/read`)
}
export function applyRoles() {
  return request.get('/workflow/options/apply-roles')
}
export function wfMessages() {
  return request.get('/workflow/messages')
}
export function readWfMessage(id) {
  return request.post(`/workflow/messages/${id}/read`)
}
export function readAllWfMessages() {
  return request.post('/workflow/messages/read-all')
}

export function listCategories() {
  return request.get('/workflow/admin/categories')
}
export function addCategory(data) {
  return request.post('/workflow/admin/categories', data)
}
export function updateCategory(id, data) {
  return request.put(`/workflow/admin/categories/${id}`, data)
}
export function deleteCategory(id) {
  return request.delete(`/workflow/admin/categories/${id}`)
}
export function listForms(params) {
  return request.get('/workflow/admin/forms', { params })
}
export function addForm(data) {
  return request.post('/workflow/admin/forms', data)
}
export function updateForm(id, data) {
  return request.put(`/workflow/admin/forms/${id}`, data)
}
export function deleteForm(id) {
  return request.delete(`/workflow/admin/forms/${id}`)
}
export function listDefinitions(params) {
  return request.get('/workflow/admin/definitions', { params })
}
export function getDefinition(id) {
  return request.get(`/workflow/admin/definitions/${id}`)
}
export function addDefinition(data) {
  return request.post('/workflow/admin/definitions', data)
}
export function updateDefinition(id, data) {
  return request.put(`/workflow/admin/definitions/${id}`, data)
}
export function deleteDefinition(id) {
  return request.delete(`/workflow/admin/definitions/${id}`)
}
export function publishDefinition(id, data) {
  return request.post(`/workflow/admin/definitions/${id}/publish`, data || {})
}
export function listInstances(params) {
  return request.get('/workflow/admin/instances', { params })
}
export function terminateInstance(id, data) {
  return request.post(`/workflow/admin/instances/${id}/terminate`, data)
}
export function designerUsers() {
  return request.get('/workflow/admin/options/users')
}
export function designerRoles() {
  return request.get('/workflow/admin/options/roles')
}
