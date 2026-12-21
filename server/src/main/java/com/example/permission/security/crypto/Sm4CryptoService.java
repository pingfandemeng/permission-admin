package com.example.permission.security.crypto;

import org.bouncycastle.crypto.InvalidCipherTextException;
import org.bouncycastle.crypto.engines.SM4Engine;
import org.bouncycastle.crypto.modes.CBCBlockCipher;
import org.bouncycastle.crypto.paddings.PKCS7Padding;
import org.bouncycastle.crypto.paddings.PaddedBufferedBlockCipher;
import org.bouncycastle.crypto.params.KeyParameter;
import org.bouncycastle.crypto.params.ParametersWithIV;
import org.springframework.stereotype.Service;

import java.util.Arrays;

/**
 * SM4/CBC/PKCS#7 加解密。每次调用新建 cipher，线程安全。
 */
@Service
public class Sm4CryptoService {

    public byte[] encrypt(byte[] plain, byte[] key, byte[] iv) {
        PaddedBufferedBlockCipher cipher = newCipher(true, key, iv);
        byte[] out = new byte[cipher.getOutputSize(plain.length)];
        int len = cipher.processBytes(plain, 0, plain.length, out, 0);
        try {
            len += cipher.doFinal(out, len);
        } catch (InvalidCipherTextException e) {
            throw new IllegalStateException("SM4 加密失败", e);
        }
        return Arrays.copyOf(out, len);
    }

    public byte[] decrypt(byte[] cipherText, byte[] key, byte[] iv) {
        PaddedBufferedBlockCipher cipher = newCipher(false, key, iv);
        byte[] out = new byte[cipher.getOutputSize(cipherText.length)];
        int len = cipher.processBytes(cipherText, 0, cipherText.length, out, 0);
        try {
            len += cipher.doFinal(out, len);
        } catch (InvalidCipherTextException e) {
            throw new IllegalStateException("SM4 解密失败", e);
        }
        return Arrays.copyOf(out, len);
    }

    private PaddedBufferedBlockCipher newCipher(boolean forEncryption, byte[] key, byte[] iv) {
        CBCBlockCipher cbc = new CBCBlockCipher(new SM4Engine());
        PaddedBufferedBlockCipher cipher = new PaddedBufferedBlockCipher(cbc, new PKCS7Padding());
        cipher.init(forEncryption, new ParametersWithIV(new KeyParameter(key), iv));
        return cipher;
    }
}
