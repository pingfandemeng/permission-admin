/**
 * 国密算法前端封装（与后端 security/crypto 逐字节一致）。
 * - SM2：仅用于握手（C1C3C2，密文 hex 含 04 未压缩点前缀；验签 r||s 64 字节 hex）
 * - SM4：CBC + PKCS#7，每条消息随机 16 字节 IV
 * - SM3 / HMAC-SM3（RFC 2104，块长 64 字节）
 * - KDF：HMAC-SM3(masterKey, "pm:enc:v1"|"pm:mac:v1" || sessionId)
 */
import smCrypto from 'sm-crypto'

// sm-crypto 为 CommonJS 包：用默认导入再解构，保证 Vite 与 Node 契约测试行为一致
const { sm2, sm3, sm4 } = smCrypto

const HEX_CHARS = '0123456789abcdef'

/** 无 body 请求的 ciphertextDigest：SM3(空字节) 的小写 hex */
export const SM3_EMPTY_HEX = '1ab21d8355cfa17f8e61194831e81a8f22bec8c728fefb747ed035eb5082aa2b'
export const ALGORITHM = 'SM4-CBC-HMAC-SM3'
export const PROTOCOL_VERSION = '1'

// ---------------- 编码 / 字节工具 ----------------

export function utf8ToBytes(str) {
  return new TextEncoder().encode(str)
}

export function bytesToUtf8(bytes) {
  return new TextDecoder('utf-8').decode(bytes)
}

export function bytesToHex(bytes) {
  let out = ''
  for (let i = 0; i < bytes.length; i++) {
    const b = bytes[i]
    out += HEX_CHARS[(b >> 4) & 0x0f] + HEX_CHARS[b & 0x0f]
  }
  return out
}

export function hexToBytes(hex) {
  if (typeof hex !== 'string' || hex.length % 2 !== 0 || !/^[0-9a-fA-F]*$/.test(hex)) {
    throw new Error('非法 hex 字符串')
  }
  const out = new Uint8Array(hex.length / 2)
  for (let i = 0; i < out.length; i++) {
    out[i] = parseInt(hex.substr(i * 2, 2), 16)
  }
  return out
}

export function bytesToBase64(bytes) {
  let bin = ''
  const chunk = 0x8000
  for (let i = 0; i < bytes.length; i += chunk) {
    bin += String.fromCharCode.apply(null, bytes.subarray(i, i + chunk))
  }
  return btoa(bin)
}

export function base64ToBytes(b64) {
  const bin = atob(b64)
  const out = new Uint8Array(bin.length)
  for (let i = 0; i < bin.length; i++) {
    out[i] = bin.charCodeAt(i)
  }
  return out
}

export function randomBytes(len) {
  const out = new Uint8Array(len)
  crypto.getRandomValues(out)
  return out
}

export function concatBytes(...chunks) {
  let total = 0
  for (const c of chunks) total += c.length
  const out = new Uint8Array(total)
  let offset = 0
  for (const c of chunks) {
    out.set(c, offset)
    offset += c.length
  }
  return out
}

export function isHex(s) {
  return typeof s === 'string' && s.length > 0 && /^[0-9a-fA-F]+$/.test(s)
}

export function constantTimeEqualHex(a, b) {
  if (typeof a !== 'string' || typeof b !== 'string') return false
  const x = a.toLowerCase()
  const y = b.toLowerCase()
  if (x.length !== y.length) return false
  let diff = 0
  for (let i = 0; i < x.length; i++) {
    diff |= x.charCodeAt(i) ^ y.charCodeAt(i)
  }
  return diff === 0
}

// ---------------- SM3 / HMAC-SM3 / KDF ----------------

export function sm3Hex(bytes) {
  return sm3(Array.from(bytes))
}

export function sm3Bytes(bytes) {
  return hexToBytes(sm3Hex(bytes))
}

/** HMAC-SM3（RFC 2104，块长 64 字节），返回 32 字节 Uint8Array */
export function hmacSm3(keyBytes, msgBytes) {
  const BLOCK = 64
  let key = keyBytes instanceof Uint8Array ? keyBytes : Uint8Array.from(keyBytes)
  if (key.length > BLOCK) {
    key = sm3Bytes(key)
  }
  const k = new Uint8Array(BLOCK)
  k.set(key)
  const ipad = new Uint8Array(BLOCK)
  const opad = new Uint8Array(BLOCK)
  for (let i = 0; i < BLOCK; i++) {
    ipad[i] = k[i] ^ 0x36
    opad[i] = k[i] ^ 0x5c
  }
  const inner = sm3Bytes(concatBytes(ipad, msgBytes))
  return sm3Bytes(concatBytes(opad, inner))
}

export function hmacSm3Hex(keyBytes, msgBytes) {
  return bytesToHex(hmacSm3(keyBytes, msgBytes))
}

/** 由 32 字节 masterKey + sessionId（64 hex）派生会话密钥 */
export function deriveKeys(masterKey, sessionId) {
  const encKey = hmacSm3(masterKey, utf8ToBytes('pm:enc:v1' + sessionId)).slice(0, 16)
  const macKey = hmacSm3(masterKey, utf8ToBytes('pm:mac:v1' + sessionId))
  return { encKey, macKey }
}

// ---------------- SM4-CBC ----------------

export function sm4CbcEncrypt(plainBytes, keyBytes, ivBytes) {
  const out = sm4.encrypt(Array.from(plainBytes), Array.from(keyBytes), {
    mode: 'cbc',
    iv: Array.from(ivBytes),
    padding: 'pkcs#7',
    output: 'array'
  })
  return Uint8Array.from(out)
}

export function sm4CbcDecrypt(cipherBytes, keyBytes, ivBytes) {
  const out = sm4.decrypt(Array.from(cipherBytes), Array.from(keyBytes), {
    mode: 'cbc',
    iv: Array.from(ivBytes),
    padding: 'pkcs#7',
    output: 'array'
  })
  return Uint8Array.from(out)
}

// ---------------- SM2 ----------------

/**
 * SM2 加密（C1C3C2）。sm-crypto 的 doEncrypt 输出不含 04 前缀，这里补回未压缩点前缀，
 * 与后端 BouncyCastle SM2Engine 输出格式（04 || X || Y || C3 || C2）保持一致。
 */
export function sm2EncryptHex(plainBytes, publicKeyHex) {
  const raw = sm2.doEncrypt(Array.from(plainBytes), publicKeyHex, 1)
  return '04' + raw
}

/** SM2 验签（SM3withSM2，默认 userId=1234567812345678，r||s 64 字节 hex） */
export function sm2Verify(msgBytes, signatureHex, publicKeyHex) {
  return sm2.doVerifySignature(Array.from(msgBytes), signatureHex, publicKeyHex, { hash: true })
}

// ---------------- canonical string（严格按方案 4.1.2 / 4.3 / 4.4 / 4.5） ----------------

export function buildHandshakeCanonical(d) {
  return [
    'pm-handshake-v1',
    d.handshakeId,
    d.encKeyId,
    d.serverPublicKey,
    d.signKeyId,
    String(d.serverTime),
    String(d.expiresIn),
    String(d.encryptToken)
  ].join('\n')
}

export function buildSessionCanonical(d) {
  return ['pm-session-v1', d.sessionId, String(d.serverTime), String(d.expiresIn), String(d.encryptToken)].join('\n')
}

export function buildRequestCanonical(d) {
  return [
    'pm-request-v1',
    String(d.method || '').toUpperCase(),
    d.path,
    d.rawQuery || '',
    d.sessionId,
    String(d.timestamp),
    d.nonce,
    d.ivBase64 || '',
    d.ciphertextDigest,
    d.authDigest || '-'
  ].join('\n')
}

export function buildResponseCanonical(d) {
  return [
    'pm-response-v1',
    String(d.status),
    d.sessionId,
    String(d.timestamp),
    d.nonce,
    d.ivBase64 || '',
    d.ciphertextDigest
  ].join('\n')
}
