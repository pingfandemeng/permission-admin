import request from '@/utils/request'

export function getProfile() {
  return request.get('/system/profile')
}

export function updateProfile(data) {
  return request.put('/system/profile', data)
}

export function updatePassword(data) {
  return request.put('/system/profile/password', data)
}
