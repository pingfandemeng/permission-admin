package com.example.permission.security.crypto;

import org.bouncycastle.crypto.digests.SM3Digest;
import org.bouncycastle.crypto.macs.HMac;
import org.bouncycastle.crypto.params.KeyParameter;

import java.util.Arrays;

/**
 * SM3 摘要、HMAC-SM3 与 HMAC-SM3 KDF。
 * KDF 定义见方案 4.1.1：
 *   encKey = HMAC-SM3(masterKey, "pm:enc:v1" || sessionId)[0:16]
 *   macKey = HMAC-SM3(masterKey, "pm:mac:v1" || sessionId)[0:32]
 * 其中 masterKey 为 32 字节原始二进制，sessionId 为 64 字符小写 hex 的 ASCII 字节。
 */
public final class Sm3Kdf {

    private Sm3Kdf() {
    }

    public static byte[] sm3(byte[] data) {
        SM3Digest digest = new SM3Digest();
        digest.update(data, 0, data.length);
        byte[] out = new byte[digest.getDigestSize()];
        digest.doFinal(out, 0);
        return out;
    }

    public static String sm3Hex(byte[] data) {
        return CryptoUtils.bytesToHex(sm3(data));
    }

    /** HMAC-SM3（RFC 2104，块长 64 字节） */
    public static byte[] hmacSm3(byte[] key, byte[] msg) {
        HMac hmac = new HMac(new SM3Digest());
        hmac.init(new KeyParameter(key));
        hmac.update(msg, 0, msg.length);
        byte[] out = new byte[hmac.getMacSize()];
        hmac.doFinal(out, 0);
        return out;
    }

    public static String hmacSm3Hex(byte[] key, String msgUtf8) {
        return CryptoUtils.bytesToHex(hmacSm3(key, CryptoUtils.utf8(msgUtf8)));
    }

    public static byte[] deriveEncKey(byte[] masterKey, String sessionId) {
        byte[] out = hmacSm3(masterKey, CryptoUtils.utf8(CryptoConstants.KDF_ENC_LABEL + sessionId));
        return Arrays.copyOf(out, 16);
    }

    public static byte[] deriveMacKey(byte[] masterKey, String sessionId) {
        return hmacSm3(masterKey, CryptoUtils.utf8(CryptoConstants.KDF_MAC_LABEL + sessionId));
    }
}
