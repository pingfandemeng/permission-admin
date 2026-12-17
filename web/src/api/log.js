import request from '@/utils/request'

// 操作日志
export function listOperLogs(params) {
  return request.get('/system/oper-logs', { params })
}

export function deleteOperLogs(ids) {
  return request.delete(`/system/oper-logs/${ids}`)
}

export function cleanOperLogs() {
  return request.delete('/system/oper-logs/clean')
}

// 登录日志
export function listLoginLogs(params) {
  return request.get('/system/login-logs', { params })
}

export function deleteLoginLogs(ids) {
  return request.delete(`/system/login-logs/${ids}`)
}

export function cleanLoginLogs() {
  return request.delete('/system/login-logs/clean')
}
