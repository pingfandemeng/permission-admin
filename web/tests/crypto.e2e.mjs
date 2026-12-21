/**
 * 国密接口加密 E2E（Node 直连后端 127.0.0.1:8080，enforce 模式）：
 *   cd web && SIGN_PUB=<公钥hex> node tests/crypto.e2e.mjs
 * 覆盖：握手（验签）、加密登录 + Token 加密（X-Crypto-Auth）、加密列表请求/响应解密与验签、
 *       5002 失效后的重新握手重试、协议错误码（5001/5002/5003/5004/5005/5007/5009）、/error 明文。
 */
import assert from 'node:assert/strict'
import { execFileSync } from 'node:child_process'
import smCrypto from 'sm-crypto'
const { sm2 } = smCrypto
import * as C from '../src/utils/crypto.js'

const BASE = process.env.BASE || 'http://127.0.0.1:8080/api'
const SIGN_PUB = process.env.SIGN_PUB
if (!SIGN_PUB) {
  console.error('缺少 SIGN_PUB 环境变量（服务端签名公钥 hex）')
  process.exit(2)
}

let passed = 0
let failed = 0
function ok(cond, msg) {
  if (cond) { passed++; console.log('  ok  ' + msg) } else { failed++; console.log('  FAIL ' + msg) }
}

function redisGet(key) {
  return execFileSync('redis-cli', ['get', key]).toString().trim()
}

async function http(method, path, { headers = {}, body } = {}) {
  const res = await fetch(BASE + path, { method, headers, body })
  const text = await res.text()
  let json = null
  try { json = JSON.parse(text) } catch { /* plain text / html */ }
  return { status: res.status, headers: res.headers, text, json }
}

let session = null

async function handshake() {
  const r = await http('GET', '/crypto/handshake')
  if (r.status !== 200 || r.json?.code !== 200) throw new Error('握手初始化失败: ' + r.text.slice(0, 200))
  const init = r.json.data
  assert.equal(init.enabled, true, '服务端加密已启用')
  assert.equal(C.sm2Verify(C.utf8ToBytes(C.buildHandshakeCanonical(init)), init.signature, SIGN_PUB), true, '握手签名校验通过')

  const masterKey = C.randomBytes(32)
  const encryptedMasterKey = C.sm2EncryptHex(masterKey, init.serverPublicKey)
  const clientNonce = C.bytesToHex(C.randomBytes(16))
  const clientTime = Date.now() + (init.serverTime - Date.now())
  const s = await http('POST', '/crypto/handshake', {
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ handshakeId: init.handshakeId, encryptedMasterKey, clientNonce, clientTime })
  })
  if (s.json?.code !== 200) throw new Error('握手提交失败: ' + s.text.slice(0, 300))
  const data = s.json.data
  assert.equal(C.sm2Verify(C.utf8ToBytes(C.buildSessionCanonical(data)), data.signature, SIGN_PUB), true, '会话签名校验通过')
  const { encKey, macKey } = C.deriveKeys(masterKey, data.sessionId)
  session = {
    sessionId: data.sessionId, encKey, macKey, encryptToken: data.encryptToken,
    clockOffset: data.serverTime - Date.now(), expiresIn: data.expiresIn
  }
  return session
}

/** 构造一次加密请求；传 token 时走 X-Crypto-Auth 加密 Token */
async function buildCryptoRequest(method, path, { payload, token, s = session, tamper } = {}) {
  const [pathOnly, rawQuery = ''] = path.split('?')
  const headers = { 'Content-Type': 'application/json' }
  let bodyToSend
  let ivB64 = ''
  let ctDigest = C.SM3_EMPTY_HEX
  if (payload !== undefined && payload !== null) {
    const plain = C.utf8ToBytes(typeof payload === 'string' ? payload : JSON.stringify(payload))
    const iv = C.randomBytes(16)
    const ct = C.sm4CbcEncrypt(plain, s.encKey, iv)
    ivB64 = C.bytesToBase64(iv)
    ctDigest = C.sm3Hex(ct)
    bodyToSend = JSON.stringify({ iv: ivB64, ciphertext: C.bytesToBase64(ct) })
  }
  let authDigest = '-'
  if (token) {
    const iv = C.randomBytes(16)
    const ct = C.sm4CbcEncrypt(C.utf8ToBytes(token), s.encKey, iv)
    const authBytes = C.concatBytes(iv, ct)
    headers['X-Crypto-Auth'] = C.bytesToBase64(authBytes)
    authDigest = C.sm3Hex(authBytes)
  }
  let timestamp = String(Date.now() + (s.clockOffset || 0))
  let nonce = C.bytesToHex(C.randomBytes(16))
  if (tamper === 'timestamp') timestamp = String(Date.now() - 3600 * 1000)
  if (tamper === 'nonce') nonce = 'z'.repeat(32)
  const canonical = C.buildRequestCanonical({
    method, path: '/api' + pathOnly, rawQuery, sessionId: s.sessionId,
    timestamp, nonce, ivBase64: ivB64, ciphertextDigest: ctDigest, authDigest
  })
  let sign = C.hmacSm3Hex(s.macKey, C.utf8ToBytes(canonical))
  if (tamper === 'sign') sign = (sign[0] === '0' ? '1' : '0') + sign.slice(1)
  headers['X-Crypto-Version'] = '1'
  headers['X-Crypto-Alg'] = 'SM4-CBC-HMAC-SM3'
  headers['X-Crypto-Session'] = s.sessionId
  headers['X-Crypto-Timestamp'] = timestamp
  headers['X-Crypto-Nonce'] = nonce
  headers['X-Crypto-Sign'] = sign
  return { headers, body: bodyToSend }
}

function decryptResponse(res, s = session) {
  const h = res.headers
  assert.equal(h.get('x-crypto-session'), s.sessionId, '响应头 session 与当前会话一致')
  assert.equal(h.get('x-crypto-alg'), 'SM4-CBC-HMAC-SM3', '响应头 alg 正确')
  const env = res.json
  assert.ok(env && typeof env.iv === 'string' && typeof env.ciphertext === 'string', '响应体是加密信封 {iv,ciphertext}')
  const iv = C.base64ToBytes(env.iv)
  const ct = C.base64ToBytes(env.ciphertext)
  const ts = Number(h.get('x-crypto-timestamp'))
  assert.ok(Math.abs(ts - Date.now()) < 300 * 1000, '响应时间戳在窗口内')
  const canonical = C.buildResponseCanonical({
    status: res.status, sessionId: h.get('x-crypto-session'), timestamp: h.get('x-crypto-timestamp'),
    nonce: h.get('x-crypto-nonce'), ivBase64: env.iv, ciphertextDigest: C.sm3Hex(ct)
  })
  assert.equal(C.constantTimeEqualHex(C.hmacSm3Hex(s.macKey, C.utf8ToBytes(canonical)), h.get('x-crypto-sign')), true, '响应签名校验通过')
  return JSON.parse(C.bytesToUtf8(C.sm4CbcDecrypt(ct, s.encKey, iv)))
}

async function main() {
  console.log('== 1. 握手（GET 初始化 + POST 提交，双向 SM2 验签） ==')
  await handshake()
  ok(true, '握手成功，会话 ' + session.sessionId.slice(0, 12) + '…，encryptToken=' + session.encryptToken)

  console.log('== 2. 明文接口 / 拦截行为 ==')
  const cap = await http('GET', '/auth/captcha')
  ok(cap.status === 200 && cap.json?.code === 200, 'GET /auth/captcha 在 exclude-paths 明文放行')
  const plainList = await http('GET', '/system/users?pageNum=1&pageSize=1')
  ok(plainList.status === 400 && plainList.json?.code === 5002, 'enforce 下不带 X-Crypto-* 的接口直接 5002（明文）')
  const errPlain = await http('GET', '/error')
  ok(errPlain.headers.get('x-crypto-sign') === null, '/error 不加密（无 X-Crypto-* 响应头）')

  console.log('== 3. 加密登录 + Token 加密（X-Crypto-Auth） ==')
  const capData = cap.json.data
  const code = redisGet('captcha:' + capData.uuid)
  const loginReq = await buildCryptoRequest('POST', '/auth/login', {
    payload: { username: 'admin', password: 'Admin@123', code, uuid: capData.uuid }
  })
  const loginRes = await http('POST', '/auth/login', loginReq)
  const loginBody = decryptResponse(loginRes)
  ok(loginBody.code === 200 && !!loginBody.data?.token, '加密登录成功，响应已解密并验签，拿到 token')
  const token = loginBody.data.token
  ok(loginRes.headers.get('x-crypto-auth') === null, '登录响应未发明文 Token（token 在加密响应体内）')
  ok(loginRes.headers.get('authorization') === null, '响应无明文 Authorization 头')

  console.log('== 4. 带加密 Token 的业务请求（GET 带 query） ==')
  const listReq = await buildCryptoRequest('GET', '/system/users?pageNum=1&pageSize=5', { token })
  const listRes = await http('GET', '/system/users?pageNum=1&pageSize=5', listReq)
  const listBody = decryptResponse(listRes)
  ok(listBody.code === 200 && Array.isArray(listBody.data?.rows) && listBody.data.total > 0,
    'GET /system/users 加密请求 + 响应解密成功，total=' + listBody.data?.total)
  ok(typeof listBody.data.rows[0].createTime === 'string' && !listBody.data.rows[0].createTime.includes('T'),
    '列表时间字段已格式化（无 T）：' + listBody.data.rows[0].createTime)

  console.log('== 5. 带请求体的业务请求（GET/POST/DELETE，验 JSON 解密与 body 重写） ==')
  // 用一个唯一编码的临时字典类型做增查删全链路
  const tmpType = 'crypto_e2e_' + Date.now()
  const createReq = await buildCryptoRequest('POST', '/system/dict-types', {
    token,
    payload: { dictName: 'cryptoE2eTmp', dictType: tmpType, status: 0, remark: 'e2e' }
  })
  const createRes = await http('POST', '/system/dict-types', createReq)
  const createBody = decryptResponse(createRes)
  ok(createBody.code === 200, 'POST 加密请求体被服务端正确解密（新增字典类型 code=' + createBody.code + ' ' + (createBody.msg || '') + '）')

  // 查询刚创建的字典类型拿 id
  const queryReq = await buildCryptoRequest('GET', '/system/dict-types?pageNum=1&pageSize=10&dictType=' + tmpType, { token })
  const queryRes = await http('GET', '/system/dict-types?pageNum=1&pageSize=10&dictType=' + tmpType, queryReq)
  const queryBody = decryptResponse(queryRes)
  const createdRow = queryBody.data && queryBody.data.rows && queryBody.data.rows[0]
  ok(queryBody.code === 200 && !!createdRow, 'GET 带 query 加密请求查回临时字典类型 id=' + (createdRow && createdRow.id))

  if (createdRow) {
    const delReq = await buildCryptoRequest('DELETE', '/system/dict-types/' + createdRow.id, { token })
    const delRes = await http('DELETE', '/system/dict-types/' + createdRow.id, delReq)
    const delBody = decryptResponse(delRes)
    ok(delBody.code === 200, 'DELETE 加密请求清理临时字典类型成功')
  }

  console.log('== 6. 负向错误码（协议层返回明文 R） ==')
  const badSign = await buildCryptoRequest('GET', '/system/users?pageNum=1&pageSize=1', { token, tamper: 'sign' })
  const badSignRes = await http('GET', '/system/users?pageNum=1&pageSize=1', badSign)
  ok(badSignRes.status === 400 && badSignRes.json?.code === 5005, '篡改签名 -> 5005 SIGN_INVALID')

  const badTs = await buildCryptoRequest('GET', '/system/users?pageNum=1&pageSize=1', { token, tamper: 'timestamp' })
  const badTsRes = await http('GET', '/system/users?pageNum=1&pageSize=1', badTs)
  ok(badTsRes.status === 400 && badTsRes.json?.code === 5003, '过期时间戳 -> 5003 TIMESTAMP_INVALID')

  const badNonce = await buildCryptoRequest('GET', '/system/users?pageNum=1&pageSize=1', { token, tamper: 'nonce' })
  const badNonceRes = await http('GET', '/system/users?pageNum=1&pageSize=1', badNonce)
  ok(badNonceRes.status === 400 && badNonceRes.json?.code === 5001, '非法 nonce 格式 -> 5001 HANDSHAKE_INVALID')

  const badAlgRes = await http('GET', '/system/users?pageNum=1&pageSize=1', {
    headers: {
      'X-Crypto-Version': '1', 'X-Crypto-Alg': 'AES-CBC',
      'X-Crypto-Session': session.sessionId, 'X-Crypto-Timestamp': String(Date.now()),
      'X-Crypto-Nonce': 'a'.repeat(32), 'X-Crypto-Sign': 'a'.repeat(64)
    }
  })
  ok(badAlgRes.status === 400 && badAlgRes.json?.code === 5007, '不支持的算法 -> 5007 UNSUPPORTED_ALG')

  const plainTokenReq = await buildCryptoRequest('GET', '/system/users?pageNum=1&pageSize=1', { s: session, tamper: undefined })
  plainTokenReq.headers['Authorization'] = 'Bearer ' + token
  const plainTokenRes = await http('GET', '/system/users?pageNum=1&pageSize=1', plainTokenReq)
  ok(plainTokenRes.status === 400 && plainTokenRes.json?.code === 5009, 'enforce+encrypt-token 下明文（本系统 JWT）Token 头 -> 5009 TOKEN_REQUIRED')

  // 平台发布网关注入的站点令牌（非本系统 JWT）不得触发 5009，应忽略后继续走加密协议
  const gatewayTokenReq = await buildCryptoRequest('GET', '/system/users?pageNum=1&pageSize=1', { token })
  gatewayTokenReq.headers['Authorization'] = 'Bearer sit_ZYWmFbivUz_lo8vXGS9T3XesfqlqZfmhlLlAMCV1cMI'
  const gatewayTokenRes = await http('GET', '/system/users?pageNum=1&pageSize=1', gatewayTokenReq)
  let gatewayOk = false
  try {
    const gb = decryptResponse(gatewayTokenRes)
    gatewayOk = gb.code === 200 && gb.data?.total > 0
  } catch (e) { /* 解密失败则视为不通过 */ }
  ok(gatewayOk, '网关注入的非本系统 Authorization(Bearer sit_...) 被忽略，加密请求仍成功')

  const replayReq = await buildCryptoRequest('GET', '/system/users?pageNum=1&pageSize=1', { token })
  await http('GET', '/system/users?pageNum=1&pageSize=1', replayReq)
  const replayRes = await http('GET', '/system/users?pageNum=1&pageSize=1', replayReq)
  ok(replayRes.status === 400 && replayRes.json?.code === 5004, '重放同一 nonce -> 5004 REPLAY')

  console.log('== 7. 会话失效后重新握手重试（模拟 5002 恢复） ==')
  const staleSession = { ...session, sessionId: 'b'.repeat(64) }
  const staleReq = await buildCryptoRequest('GET', '/system/users?pageNum=1&pageSize=1', { token, s: staleSession })
  const staleRes = await http('GET', '/system/users?pageNum=1&pageSize=1', staleReq)
  ok(staleRes.status === 400 && staleRes.json?.code === 5002, '未知会话 -> 5002 SESSION_EXPIRED（明文）')
  await handshake()
  const retryReq = await buildCryptoRequest('GET', '/system/users?pageNum=1&pageSize=1', { token })
  const retryRes = await http('GET', '/system/users?pageNum=1&pageSize=1', retryReq)
  const retryBody = decryptResponse(retryRes)
  ok(retryBody.code === 200 && retryBody.data?.total > 0, '重新握手后同一 Token 重试成功')

  console.log('== 8. 加密 401（业务错误也被加密） ==')
  const unauthReq = await buildCryptoRequest('GET', '/system/users?pageNum=1&pageSize=1', { token: 'invalid.token.value' })
  const unauthRes = await http('GET', '/system/users?pageNum=1&pageSize=1', unauthReq)
  let unauthOk = false, unauthCode = null
  try {
    if (unauthRes.headers.get('x-crypto-sign') !== null) {
      const b = decryptResponse(unauthRes)
      unauthCode = b.code
      unauthOk = b.code === 401
    }
  } catch (e) { console.log('    (401 解密失败: ' + e.message + ')') }
  ok(unauthOk, '无效 Token 的 401 业务响应仍以加密信封返回（code=' + unauthCode + '）')

  console.log('== 9. 握手一次性 handshakeId 防重放 ==')
  const r1 = await http('GET', '/crypto/handshake')
  const init = r1.json.data
  const mk = C.randomBytes(32)
  const body = JSON.stringify({ handshakeId: init.handshakeId, encryptedMasterKey: C.sm2EncryptHex(mk, init.serverPublicKey), clientNonce: C.bytesToHex(C.randomBytes(16)), clientTime: init.serverTime })
  const s1 = await http('POST', '/crypto/handshake', { headers: { 'Content-Type': 'application/json' }, body })
  const s2 = await http('POST', '/crypto/handshake', { headers: { 'Content-Type': 'application/json' }, body })
  ok(s1.json?.code === 200 && s2.json?.code === 5001, '重复提交同一 handshakeId -> 第二次 5001')

  console.log('\n结果: ' + passed + ' 通过, ' + failed + ' 失败')
  process.exit(failed ? 1 : 0)
}

main().catch(e => { console.error('E2E 异常:', e); process.exit(1) })
