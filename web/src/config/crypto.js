/**
 * 国密接口加密的前端构建期配置：只放公开的 SM2 验签公钥（按 signKeyId 映射），绝不放私钥。
 * 通过 Vite 环境变量注入：VITE_CRYPTO_SIGN_KEYS={"sm2-sign-v1":"04..."}
 */
const rawKeys = import.meta.env.VITE_CRYPTO_SIGN_KEYS || ''

let signKeys = {}
if (rawKeys) {
  try {
    signKeys = typeof rawKeys === 'string' ? JSON.parse(rawKeys) : rawKeys
  } catch (e) {
    console.error('[crypto] VITE_CRYPTO_SIGN_KEYS 不是合法 JSON，握手验签将失败')
  }
}

/** 仅本地开发允许临时跳过握手验签（生产构建不生效） */
export const CRYPTO_ALLOW_UNPINNED =
  !!import.meta.env.DEV && import.meta.env.VITE_CRYPTO_ALLOW_UNPINNED === 'true'

export function getSignPublicKey(signKeyId) {
  return (signKeys && signKeyId && signKeys[signKeyId]) || ''
}
