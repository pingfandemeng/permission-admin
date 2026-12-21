package com.example.permission.security.crypto.tool;

import org.bouncycastle.asn1.gm.GMNamedCurves;
import org.bouncycastle.asn1.x9.X9ECParameters;
import org.bouncycastle.jce.provider.BouncyCastleProvider;

import java.math.BigInteger;
import java.security.SecureRandom;
import java.security.Security;

/**
 * 开发/运维工具：生成两组 SM2 密钥对（加密用 / 签名用），打印为环境变量。
 * 不注册为 Spring Bean，不参与运行时。用法见 README「国密接口加密」。
 */
public final class CryptoKeyGenerator {

    static {
        if (Security.getProvider(BouncyCastleProvider.PROVIDER_NAME) == null) {
            Security.addProvider(new BouncyCastleProvider());
        }
    }

    private CryptoKeyGenerator() {
    }

    public static void main(String[] args) {
        String suffix = args.length > 0 && args[0].trim().length() > 0 ? args[0].trim() : "";
        String encKeyId = "sm2-enc" + (suffix.isEmpty() ? "-v1" : "-" + suffix);
        String signKeyId = "sm2-sign" + (suffix.isEmpty() ? "-v1" : "-" + suffix);

        String[] enc = generateKeyPair();
        String[] sign = generateKeyPair();

        System.out.println("# ===== 后端密钥（放入权限 600 的 env 文件或环境变量，禁止提交 Git）=====");
        System.out.println("CRYPTO_SM2_ENC_KEY_ID=" + encKeyId);
        System.out.println("CRYPTO_SM2_ENC_PUBLIC_KEY=" + enc[0]);
        System.out.println("CRYPTO_SM2_ENC_PRIVATE_KEY=" + enc[1]);
        System.out.println("CRYPTO_SM2_SIGN_KEY_ID=" + signKeyId);
        System.out.println("CRYPTO_SM2_SIGN_PUBLIC_KEY=" + sign[0]);
        System.out.println("CRYPTO_SM2_SIGN_PRIVATE_KEY=" + sign[1]);
        System.out.println();
        System.out.println("# ===== 前端构建期验签公钥（公开信息，可提交）=====");
        System.out.println("VITE_CRYPTO_SIGN_KEYS={\"" + signKeyId + "\":\"" + sign[0] + "\"}");
    }

    /** @return [publicKeyHex(130, 04 开头), privateKeyHex(64)] */
    private static String[] generateKeyPair() {
        X9ECParameters ec = GMNamedCurves.getByName("sm2p256v1");
        BigInteger n = ec.getN();
        BigInteger d;
        do {
            d = new BigInteger(n.bitLength(), new SecureRandom()).mod(n.subtract(BigInteger.ONE)).add(BigInteger.ONE);
        } while (d.equals(n));
        byte[] pub = ec.getG().multiply(d).normalize().getEncoded(false);
        return new String[]{bytesToHex(pub), leftPad64(d.toString(16))};
    }

    private static String bytesToHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            sb.append(String.format("%02x", b & 0xFF));
        }
        return sb.toString();
    }

    private static String leftPad64(String hex) {
        StringBuilder sb = new StringBuilder(hex);
        while (sb.length() < 64) {
            sb.insert(0, '0');
        }
        return sb.toString();
    }
}
