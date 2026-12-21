package com.example.permission.security.crypto;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.bouncycastle.asn1.gm.GMNamedCurves;
import org.bouncycastle.asn1.x9.X9ECParameters;
import org.bouncycastle.crypto.CryptoException;
import org.bouncycastle.crypto.engines.SM2Engine;
import org.bouncycastle.crypto.params.ECDomainParameters;
import org.bouncycastle.crypto.params.ECPrivateKeyParameters;
import org.bouncycastle.crypto.params.ECPublicKeyParameters;
import org.bouncycastle.crypto.params.ParametersWithRandom;
import org.bouncycastle.crypto.signers.PlainDSAEncoding;
import org.bouncycastle.crypto.signers.SM2Signer;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.springframework.stereotype.Service;

import javax.annotation.PostConstruct;
import java.math.BigInteger;
import java.security.SecureRandom;
import java.security.Security;

/**
 * SM2 加解密（C1C3C2，密文含 04 未压缩点前缀）与 SM2 签名/验签（SM3withSM2，r||s 64 字节 hex）。
 * 启动时校验密钥配置：enforce 下非法直接阻止启动；非 enforce 记录告警并降级为不可用（明文）。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class Sm2CryptoService {

    private static final String DEFAULT_USER_ID = "1234567812345678";

    static {
        if (Security.getProvider(BouncyCastleProvider.PROVIDER_NAME) == null) {
            Security.addProvider(new BouncyCastleProvider());
        }
    }

    private final CryptoProperties props;

    private final SecureRandom secureRandom = new SecureRandom();
    private X9ECParameters ecParameters;
    private ECDomainParameters domainParameters;
    private volatile boolean available = false;

    @PostConstruct
    void init() {
        this.ecParameters = GMNamedCurves.getByName(CryptoConstants.SM2_CURVE);
        this.domainParameters = new ECDomainParameters(
                ecParameters.getCurve(), ecParameters.getG(), ecParameters.getN(), ecParameters.getH());
        if (props.isOff()) {
            log.info("[crypto] 国密接口加密未启用: enabled={}, mode={}", props.isEnabled(), props.getMode());
            return;
        }
        try {
            validateKeyPair("SM2 加密", props.getSm2().getEncPublicKey(), props.getSm2().getEncPrivateKey());
            validateKeyPair("SM2 签名", props.getSm2().getSignPublicKey(), props.getSm2().getSignPrivateKey());
            this.available = true;
            log.info("[crypto] 国密接口加密已启用: mode={}, algorithm={}, encryptToken={}, allowPlaintextToken={}, encKeyId={}, signKeyId={}",
                    props.getMode(), props.getAlgorithm(), props.isEncryptToken(), props.isAllowPlaintextToken(),
                    props.getSm2().getEncKeyId(), props.getSm2().getSignKeyId());
        } catch (Exception e) {
            if (props.isEnforce()) {
                throw new IllegalStateException("[crypto] enforce 模式下 SM2 密钥配置无效: " + e.getMessage(), e);
            }
            this.available = false;
            log.error("[crypto] SM2 密钥配置无效，当前 mode={} 已降级为明文（不提供加密能力）: {}",
                    props.getMode(), e.getMessage());
        }
    }

    public boolean isAvailable() {
        return available;
    }

    /** 校验：公钥 130 位 04 开头 hex，私钥 64 位 hex，且私钥推导出的公钥必须与配置一致 */
    private void validateKeyPair(String label, String publicKeyHex, String privateKeyHex) {
        if (isBlank(publicKeyHex) || isBlank(privateKeyHex)) {
            throw new IllegalArgumentException(label + " 公钥/私钥未配置");
        }
        String pub = publicKeyHex.trim().toLowerCase();
        String priv = privateKeyHex.trim().toLowerCase();
        if (pub.length() != 130 || !pub.startsWith("04") || !CryptoUtils.isHex(pub)) {
            throw new IllegalArgumentException(label + " 公钥格式非法（需 130 位 04 开头 hex）");
        }
        if (priv.length() != 64 || !CryptoUtils.isHex(priv)) {
            throw new IllegalArgumentException(label + " 私钥格式非法（需 64 位 hex）");
        }
        String derived = derivePublicKeyHex(priv);
        if (!derived.equals(pub)) {
            throw new IllegalArgumentException(label + " 公钥与私钥不匹配");
        }
    }

    /** 由私钥推导未压缩公钥（130 位 hex，04 开头） */
    public String derivePublicKeyHex(String privateKeyHex) {
        BigInteger d = new BigInteger(privateKeyHex, 16);
        byte[] encoded = domainParameters.getG().multiply(d).normalize().getEncoded(false);
        return CryptoUtils.bytesToHex(encoded);
    }

    /** SM2 加密（C1C3C2），返回 C1(65B, 04 前缀) || C3(32B) || C2 */
    public byte[] encrypt(byte[] plain, String publicKeyHex) {
        ECPublicKeyParameters pub = new ECPublicKeyParameters(
                ecParameters.getCurve().decodePoint(CryptoUtils.hexToBytes(publicKeyHex)), domainParameters);
        SM2Engine engine = new SM2Engine(SM2Engine.Mode.C1C3C2);
        engine.init(true, new ParametersWithRandom(pub, secureRandom));
        try {
            return engine.processBlock(plain, 0, plain.length);
        } catch (Exception e) {
            throw new IllegalStateException("SM2 加密失败", e);
        }
    }

    /** SM2 解密（C1C3C2，使用配置的加密私钥） */
    public byte[] decryptWithEncKey(byte[] cipher) {
        ECPrivateKeyParameters priv = new ECPrivateKeyParameters(
                new BigInteger(props.getSm2().getEncPrivateKey().trim(), 16), domainParameters);
        SM2Engine engine = new SM2Engine(SM2Engine.Mode.C1C3C2);
        engine.init(false, priv);
        try {
            return engine.processBlock(cipher, 0, cipher.length);
        } catch (Exception e) {
            throw new IllegalStateException("SM2 解密失败", e);
        }
    }

    /** SM2 签名（SM3withSM2，默认 userId，输出 r||s 64 字节 hex 128 字符） */
    public byte[] sign(byte[] msg, String privateKeyHex) {
        ECPrivateKeyParameters priv = new ECPrivateKeyParameters(
                new BigInteger(privateKeyHex.trim(), 16), domainParameters);
        SM2Signer signer = new SM2Signer(PlainDSAEncoding.INSTANCE);
        signer.init(true, new ParametersWithRandom(priv, secureRandom));
        signer.update(msg, 0, msg.length);
        try {
            return signer.generateSignature();
        } catch (CryptoException e) {
            throw new IllegalStateException("SM2 签名失败", e);
        }
    }

    public byte[] signWithSignKey(byte[] msg) {
        return sign(msg, props.getSm2().getSignPrivateKey());
    }

    public boolean verify(byte[] msg, byte[] signature, String publicKeyHex) {
        ECPublicKeyParameters pub = new ECPublicKeyParameters(
                ecParameters.getCurve().decodePoint(CryptoUtils.hexToBytes(publicKeyHex)), domainParameters);
        SM2Signer signer = new SM2Signer(PlainDSAEncoding.INSTANCE);
        signer.init(false, pub);
        signer.update(msg, 0, msg.length);
        return signer.verifySignature(signature);
    }

    public String getEncKeyId() {
        return props.getSm2().getEncKeyId();
    }

    public String getEncPublicKey() {
        return props.getSm2().getEncPublicKey().trim().toLowerCase();
    }

    public String getSignKeyId() {
        return props.getSm2().getSignKeyId();
    }

    public String getSignPublicKey() {
        return props.getSm2().getSignPublicKey().trim().toLowerCase();
    }

    private static boolean isBlank(String s) {
        return s == null || s.trim().isEmpty();
    }
}
