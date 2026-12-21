/**
 * 国密握手 API。
 * 使用独立的 rawRequest（不带加密拦截器，直接返回 axios response），
 * 避免握手请求递归触发握手。
 */
import axios from 'axios'

export const rawRequest = axios.create({
  baseURL: '/api',
  timeout: 15000
})

/** 第一步：获取服务端公钥、一次性握手 ID 与 SM2 签名（明文） */
export function getHandshakeInit() {
  return rawRequest.get('/crypto/handshake')
}

/** 第二步：提交 SM2 加密后的 masterKey，建立会话（明文） */
export function submitHandshake(data) {
  return rawRequest.post('/crypto/handshake', data)
}
