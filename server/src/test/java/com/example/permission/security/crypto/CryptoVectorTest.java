package com.example.permission.security.crypto;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 固定向量测试：与方案文档 4.1.3 完全一致（前后端必须逐字节相同）。
 * 任何算法/编码/拼接改动都必须在此失败。
 */
class CryptoVectorTest {

    private static final String MASTER_KEY_HEX =
            "000102030405060708090a0b0c0d0e0f101112131415161718191a1b1c1d1e1f";
    private static final String SESSION_ID =
            "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa";
    private static final String IV_HEX = "000102030405060708090a0b0c0d0e0f";
    private static final String IV_BASE64 = "AAECAwQFBgcICQoLDA0ODw==";
    private static final String DEADBEEF_B64 = "3q2+7w==";
    private static final String NONCE = "00112233445566778899aabbccddeeff";
    private static final String RESP_NONCE = "ffeeddccbbaa99887766554433221100";

    @Test
    void sm3KnownVectors() {
        assertEquals("66c7f0f462eeedd9d1f2d46bdc10e4e24167c4875cf2f7a2297da02b8f4ba8e0",
                Sm3Kdf.sm3Hex("abc".getBytes(StandardCharsets.UTF_8)));
        assertEquals("70e2d0cd110896779160294b3beb197292940b4354b5af248200dec7da7556ae",
                Sm3Kdf.sm3Hex(CryptoUtils.hexToBytes("deadbeef")));
        assertEquals(CryptoConstants.SM3_EMPTY_HEX, Sm3Kdf.sm3Hex(new byte[0]));
        assertEquals("1ab21d8355cfa17f8e61194831e81a8f22bec8c728fefb747ed035eb5082aa2b",
                CryptoConstants.SM3_EMPTY_HEX);
    }

    @Test
    void hmacSm3KdfVectors() {
        byte[] masterKey = CryptoUtils.hexToBytes(MASTER_KEY_HEX);
        assertEquals("6ce49b9e58b689cbb043341d1aa02027",
                CryptoUtils.bytesToHex(Sm3Kdf.deriveEncKey(masterKey, SESSION_ID)));
        assertEquals("165cb41737174b0b12693887df02028f9c9fb9844727ff36f1c10bcd9a322378",
                CryptoUtils.bytesToHex(Sm3Kdf.deriveMacKey(masterKey, SESSION_ID)));
    }

    @Test
    void requestCanonicalVector() {
        String canonical = CryptoFilter.requestCanonical("POST", "/api/auth/login", "", SESSION_ID,
                "1760000000000", NONCE, IV_BASE64,
                "70e2d0cd110896779160294b3beb197292940b4354b5af248200dec7da7556ae", "-");
        assertEquals("pm-request-v1\n"
                + "POST\n"
                + "/api/auth/login\n"
                + "\n"
                + SESSION_ID + "\n"
                + "1760000000000\n"
                + NONCE + "\n"
                + IV_BASE64 + "\n"
                + "70e2d0cd110896779160294b3beb197292940b4354b5af248200dec7da7556ae\n"
                + "-", canonical);

        byte[] macKey = CryptoUtils.hexToBytes("165cb41737174b0b12693887df02028f9c9fb9844727ff36f1c10bcd9a322378");
        assertEquals("05d212abab7e99b63f1b6980d30438f91cd3df7d2db1e9e85c7a97182177aabe",
                Sm3Kdf.hmacSm3Hex(macKey, canonical));
    }

    @Test
    void responseCanonicalVector() {
        String canonical = CryptoFilter.responseCanonical(200, SESSION_ID, "1760000000001", RESP_NONCE,
                IV_BASE64, "70e2d0cd110896779160294b3beb197292940b4354b5af248200dec7da7556ae");
        assertEquals("pm-response-v1\n"
                + "200\n"
                + SESSION_ID + "\n"
                + "1760000000001\n"
                + RESP_NONCE + "\n"
                + IV_BASE64 + "\n"
                + "70e2d0cd110896779160294b3beb197292940b4354b5af248200dec7da7556ae", canonical);

        byte[] macKey = CryptoUtils.hexToBytes("165cb41737174b0b12693887df02028f9c9fb9844727ff36f1c10bcd9a322378");
        assertEquals("eb555d8ed43b7360cf29a32c22675a612c744937b15c11e15536062ad4efa36d",
                Sm3Kdf.hmacSm3Hex(macKey, canonical));
    }

    @Test
    void digestOfDecodedCiphertextNotBase64String() {
        byte[] cipherBytes = CryptoUtils.base64ToBytes(DEADBEEF_B64);
        assertEquals("deadbeef", CryptoUtils.bytesToHex(cipherBytes));
        assertEquals("70e2d0cd110896779160294b3beb197292940b4354b5af248200dec7da7556ae",
                Sm3Kdf.sm3Hex(cipherBytes));
        // 不是对 Base64 字符串本身做 SM3
        assertNotEquals(Sm3Kdf.sm3Hex(cipherBytes),
                Sm3Kdf.sm3Hex("3q2+7w==".getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void sm4CbcRoundTripAndIvSensitivity() {
        Sm4CryptoService sm4 = new Sm4CryptoService();
        byte[] key = CryptoUtils.hexToBytes("0123456789abcdeffedcba9876543210");
        byte[] iv = CryptoUtils.hexToBytes(IV_HEX);
        byte[] plain = "{\"username\":\"admin\",\"msg\":\"你好，国密\"}".getBytes(StandardCharsets.UTF_8);

        byte[] cipher = sm4.encrypt(plain, key, iv);
        assertEquals(0, cipher.length % 16);
        assertArrayEquals(plain, sm4.decrypt(cipher, key, iv));

        byte[] iv2 = CryptoUtils.hexToBytes("0f0e0d0c0b0a09080706050403020100");
        byte[] cipher2 = sm4.encrypt(plain, key, iv2);
        assertFalse(java.util.Arrays.equals(cipher, cipher2), "不同 IV 密文应不同");

        // 错误密钥应失败
        byte[] wrongKey = CryptoUtils.hexToBytes("1123456789abcdeffedcba9876543210");
        assertThrows(Exception.class, () -> sm4.decrypt(cipher, wrongKey, iv));
        // 非整块密文应失败
        assertThrows(Exception.class, () -> sm4.decrypt(new byte[]{1, 2, 3}, key, iv));
        // 注意：CBC 本身不防篡改（改首块只会破坏首块明文、padding 校验发现不了）；
        // 完整性由上层 "先验 HMAC-SM3 再解密" 保证，这正是 Encrypt-then-MAC 的原因。
        byte[] tampered = cipher.clone();
        tampered[0] ^= 0x01;
        assertFalse(java.util.Arrays.equals(plain, sm4.decrypt(tampered, key, iv)));
    }

    @Test
    void sm2EncryptDecryptAndSignVerify() throws Exception {
        CryptoKeyGeneratorSupport kp = CryptoKeyGeneratorSupport.generate();
        CryptoProperties props = new CryptoProperties();
        props.getSm2().setEncPublicKey(kp.publicKeyHex);
        props.getSm2().setEncPrivateKey(kp.privateKeyHex);
        props.getSm2().setSignPublicKey(kp.publicKeyHex);
        props.getSm2().setSignPrivateKey(kp.privateKeyHex);

        Sm2CryptoService sm2 = new Sm2CryptoService(props);
        sm2.init();
        assertTrue(sm2.isAvailable());

        byte[] masterKey = CryptoUtils.randomBytes(32);
        byte[] cipher = sm2.encrypt(masterKey, kp.publicKeyHex);
        // C1(65B, 04 前缀) || C3(32B) || C2(32B)
        assertEquals(65 + 32 + 32, cipher.length);
        assertEquals(0x04, cipher[0] & 0xFF);
        assertArrayEquals(masterKey, sm2.decryptWithEncKey(cipher));

        byte[] msg = "pm-handshake-v1\ntest".getBytes(StandardCharsets.UTF_8);
        byte[] sig = sm2.signWithSignKey(msg);
        assertEquals(64, sig.length);
        assertTrue(sm2.verify(msg, sig, kp.publicKeyHex));
        assertFalse(sm2.verify("pm-handshake-v1\nother".getBytes(StandardCharsets.UTF_8), sig, kp.publicKeyHex));
    }

    /** 用 BouncyCastle 生成一组测试密钥（不依赖运行时 Spring 配置） */
    static final class CryptoKeyGeneratorSupport {
        final String publicKeyHex;
        final String privateKeyHex;

        private CryptoKeyGeneratorSupport(String publicKeyHex, String privateKeyHex) {
            this.publicKeyHex = publicKeyHex;
            this.privateKeyHex = privateKeyHex;
        }

        static CryptoKeyGeneratorSupport generate() throws Exception {
            org.bouncycastle.asn1.x9.X9ECParameters ec =
                    org.bouncycastle.asn1.gm.GMNamedCurves.getByName("sm2p256v1");
            java.security.SecureRandom random = new java.security.SecureRandom();
            java.math.BigInteger n = ec.getN();
            java.math.BigInteger d;
            do {
                d = new java.math.BigInteger(n.bitLength(), random).mod(n.subtract(java.math.BigInteger.ONE))
                        .add(java.math.BigInteger.ONE);
            } while (d.equals(n) || d.signum() == 0);
            byte[] pub = ec.getG().multiply(d).normalize().getEncoded(false);
            String pubHex = CryptoUtils.bytesToHex(pub);
            String privHex = String.format("%064x", d);
            return new CryptoKeyGeneratorSupport(pubHex, privHex);
        }
    }
}
