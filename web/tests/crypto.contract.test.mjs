/**
 * 跨端契约测试（Node 直接运行）：
 *   cd web && node tests/crypto.contract.test.mjs
 * 校验前端 crypto.js 的实现与方案 4.1.3 固定向量逐字节一致。
 * 注意：真正的跨语言互通（Node ↔ Java）由开启 enforce 后的浏览器 E2E 覆盖。
 */
import assert from 'node:assert/strict'
import smCrypto from 'sm-crypto'
const { sm2 } = smCrypto
import * as C from '../src/utils/crypto.js'

let passed = 0
function check(name, fn) {
  fn()
  passed++
  console.log('  ok  ' + name)
}

const SESSION_ID = 'a'.repeat(64)
const MASTER_KEY_HEX = '000102030405060708090a0b0c0d0e0f101112131415161718191a1b1c1d1e1f'
const IV_B64 = 'AAECAwQFBgcICQoLDA0ODw=='
const NONCE = '00112233445566778899aabbccddeeff'

check('SM3 标准向量', () => {
  assert.equal(C.sm3Hex(C.utf8ToBytes('abc')), '66c7f0f462eeedd9d1f2d46bdc10e4e24167c4875cf2f7a2297da02b8f4ba8e0')
  assert.equal(C.sm3Hex(C.hexToBytes('deadbeef')), '70e2d0cd110896779160294b3beb197292940b4354b5af248200dec7da7556ae')
  assert.equal(C.sm3Hex(new Uint8Array()), C.SM3_EMPTY_HEX)
  assert.equal(C.SM3_EMPTY_HEX, '1ab21d8355cfa17f8e61194831e81a8f22bec8c728fefb747ed035eb5082aa2b')
})

check('HMAC-SM3 KDF 固定向量', () => {
  const masterKey = C.hexToBytes(MASTER_KEY_HEX)
  const { encKey, macKey } = C.deriveKeys(masterKey, SESSION_ID)
  assert.equal(C.bytesToHex(encKey), '6ce49b9e58b689cbb043341d1aa02027')
  assert.equal(C.bytesToHex(macKey), '165cb41737174b0b12693887df02028f9c9fb9844727ff36f1c10bcd9a322378')
})

check('请求 canonical + 签名固定向量', () => {
  const canonical = C.buildRequestCanonical({
    method: 'POST',
    path: '/api/auth/login',
    rawQuery: '',
    sessionId: SESSION_ID,
    timestamp: '1760000000000',
    nonce: NONCE,
    ivBase64: IV_B64,
    ciphertextDigest: '70e2d0cd110896779160294b3beb197292940b4354b5af248200dec7da7556ae',
    authDigest: '-'
  })
  const macKey = C.hexToBytes('165cb41737174b0b12693887df02028f9c9fb9844727ff36f1c10bcd9a322378')
  assert.equal(C.hmacSm3Hex(macKey, C.utf8ToBytes(canonical)),
    '05d212abab7e99b63f1b6980d30438f91cd3df7d2db1e9e85c7a97182177aabe')
})

check('响应 canonical + 签名固定向量', () => {
  const canonical = C.buildResponseCanonical({
    status: 200,
    sessionId: SESSION_ID,
    timestamp: '1760000000001',
    nonce: 'ffeeddccbbaa99887766554433221100',
    ivBase64: IV_B64,
    ciphertextDigest: '70e2d0cd110896779160294b3beb197292940b4354b5af248200dec7da7556ae'
  })
  const macKey = C.hexToBytes('165cb41737174b0b12693887df02028f9c9fb9844727ff36f1c10bcd9a322378')
  assert.equal(C.hmacSm3Hex(macKey, C.utf8ToBytes(canonical)),
    'eb555d8ed43b7360cf29a32c22675a612c744937b15c11e15536062ad4efa36d')
})

check('ciphertextDigest 对 Base64 解码后的原始字节做 SM3', () => {
  const ctBytes = C.hexToBytes('deadbeef')
  assert.equal(C.bytesToBase64(ctBytes), '3q2+7w==')
  assert.equal(C.sm3Hex(ctBytes), '70e2d0cd110896779160294b3beb197292940b4354b5af248200dec7da7556ae')
  assert.notEqual(C.sm3Hex(ctBytes), C.sm3Hex(C.utf8ToBytes('3q2+7w==')))
})

check('Base64 / hex 编解码往返', () => {
  const bytes = C.randomBytes(37)
  assert.deepEqual(C.base64ToBytes(C.bytesToBase64(bytes)), bytes)
  assert.deepEqual(C.hexToBytes(C.bytesToHex(bytes)), bytes)
})

check('SM4-CBC 往返 + IV 敏感性', () => {
  const key = C.hexToBytes('0123456789abcdeffedcba9876543210')
  const iv = C.hexToBytes('000102030405060708090a0b0c0d0e0f')
  const plain = C.utf8ToBytes('{"username":"admin","msg":"你好，国密"}')
  const ct = C.sm4CbcEncrypt(plain, key, iv)
  assert.equal(ct.length % 16, 0)
  assert.deepEqual(C.sm4CbcDecrypt(ct, key, iv), plain)

  const iv2 = C.hexToBytes('0f0e0d0c0b0a09080706050403020100')
  assert.notDeepEqual(C.sm4CbcEncrypt(plain, key, iv2), ct)
  assert.throws(() => C.sm4CbcDecrypt(ct, C.hexToBytes('1123456789abcdeffedcba9876543210'), iv))
})

check('SM2 加密含 04 前缀（C1 65 字节）', () => {
  const { publicKey, privateKey } = sm2.generateKeyPairHex()
  const masterKey = C.randomBytes(32)
  const cipherHex = C.sm2EncryptHex(masterKey, publicKey)
  assert.equal(cipherHex.length, (65 + 32 + 32) * 2)
  assert.equal(cipherHex.slice(0, 2), '04')
  // sm-crypto doDecrypt 期望去掉 04 前缀的 hex
  const plainHex = sm2.doDecrypt(cipherHex.slice(2), privateKey, 1, { output: 'array' })
  assert.deepEqual(Uint8Array.from(plainHex), masterKey)
})

check('SM2 验签（r||s 128 hex，默认 userId）', () => {
  const { publicKey, privateKey } = sm2.generateKeyPairHex()
  const msg = C.utf8ToBytes('pm-handshake-v1\ntest')
  const sig = sm2.doSignature(Array.from(msg), privateKey, { hash: true })
  assert.equal(sig.length, 128)
  assert.equal(C.sm2Verify(msg, sig, publicKey), true)
  assert.equal(C.sm2Verify(C.utf8ToBytes('pm-handshake-v1\nother'), sig, publicKey), false)
})

check('常量时间比较', () => {
  assert.equal(C.constantTimeEqualHex('ABcd', 'abcd'), true)
  assert.equal(C.constantTimeEqualHex('abcd', 'abce'), false)
  assert.equal(C.constantTimeEqualHex('abcd', 'abc'), false)
})

console.log(`\nAll ${passed} checks passed.`)
