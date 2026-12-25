package com.example.permission.security.crypto;

import com.example.permission.common.exception.ServiceException;
import com.example.permission.modules.auth.service.RateLimitService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * 国密握手业务：GET 生成一次性握手 ID + 服务端公钥签名；POST 消费握手 ID、
 * SM2 解密 masterKey、派生会话密钥写入 Redis 并返回签名后的会话信息。
 * Controller 只负责 HTTP 语义（限流 429、协议错误 400 的映射）。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CryptoHandshakeService {

    private final CryptoProperties props;
    private final Sm2CryptoService sm2;
    private final CryptoSessionService sessionService;
    private final RateLimitService rateLimitService;

    /** GET /crypto/handshake：服务端未启用时返回 enabled=false，前端走明文兼容 */
    public HandshakeInitVO init(String clientIp) {
        if (!isActive()) {
            return HandshakeInitVO.builder()
                    .enabled(false)
                    .mode(props.getMode())
                    .algorithm(props.getAlgorithm())
                    .encryptToken(false)
                    .build();
        }
        // 服务端关闭加密时不计入限流，避免前端轮询把攻击面/配额无效放大
        rateLimitService.checkCryptoInit(clientIp);
        long serverTime = System.currentTimeMillis();
        long expiresIn = props.getHandshakeTtlSeconds();
        boolean encryptToken = props.isEncryptToken();
        String handshakeId = CryptoUtils.bytesToHex(CryptoUtils.randomBytes(32));
        String encKeyId = sm2.getEncKeyId();
        String encPublicKey = sm2.getEncPublicKey();
        String signKeyId = sm2.getSignKeyId();

        sessionService.createHandshake(handshakeId, encKeyId, signKeyId);

        String signSource = String.join("\n", CryptoConstants.CANON_HANDSHAKE, handshakeId, encKeyId,
                encPublicKey, signKeyId, String.valueOf(serverTime), String.valueOf(expiresIn),
                String.valueOf(encryptToken));
        String signature = CryptoUtils.bytesToHex(sm2.signWithSignKey(CryptoUtils.utf8(signSource)));

        return HandshakeInitVO.builder()
                .enabled(true)
                .mode(props.getMode())
                .algorithm(props.getAlgorithm())
                .handshakeId(handshakeId)
                .encKeyId(encKeyId)
                .serverPublicKey(encPublicKey)
                .signKeyId(signKeyId)
                .serverTime(serverTime)
                .expiresIn(expiresIn)
                .encryptToken(encryptToken)
                .signature(signature)
                .build();
    }

    /** POST /crypto/handshake：消费握手 ID 建立会话；失败抛 ServiceException（crypto 错误码） */
    public HandshakeVO submit(CryptoHandshakeRequest req, String clientIp) {
        rateLimitService.checkCryptoHandshake(clientIp);
        if (!isActive()) {
            throw invalid();
        }
        if (req == null || isBlank(req.getHandshakeId()) || isBlank(req.getEncryptedMasterKey())
                || isBlank(req.getClientNonce()) || req.getClientTime() == null) {
            throw invalid();
        }
        String handshakeId = req.getHandshakeId().trim().toLowerCase();
        String encryptedHex = req.getEncryptedMasterKey().trim().toLowerCase();
        if (handshakeId.length() != 64 || !CryptoUtils.isHex(handshakeId)
                || req.getClientNonce().trim().length() != 32 || !CryptoUtils.isHex(req.getClientNonce().trim())
                || !CryptoUtils.isHex(encryptedHex)) {
            throw invalid();
        }
        long now = System.currentTimeMillis();
        if (Math.abs(now - req.getClientTime()) > props.getTimestampSkewSeconds() * 1000L) {
            throw new ServiceException(CryptoErrorCode.TIMESTAMP_INVALID.getCode(),
                    CryptoErrorCode.TIMESTAMP_INVALID.getMessage());
        }

        // 一次性消费握手 ID（原子 GET+DEL）
        CryptoSessionService.HandshakeRecord record = sessionService.consumeHandshake(handshakeId);
        if (record == null
                || !sm2.getEncKeyId().equals(record.getEncKeyId())
                || !sm2.getSignKeyId().equals(record.getSignKeyId())) {
            throw invalid();
        }

        // SM2 解密 masterKey：必须恰好 32 字节
        byte[] masterKey;
        try {
            masterKey = sm2.decryptWithEncKey(CryptoUtils.hexToBytes(encryptedHex));
        } catch (Exception e) {
            throw invalid();
        }
        if (masterKey == null || masterKey.length != 32) {
            throw invalid();
        }

        // 派生会话密钥并写入 Redis
        String sessionId = CryptoUtils.bytesToHex(CryptoUtils.randomBytes(32));
        byte[] encKey = Sm3Kdf.deriveEncKey(masterKey, sessionId);
        byte[] macKey = Sm3Kdf.deriveMacKey(masterKey, sessionId);
        long serverTime = System.currentTimeMillis();
        long expiresIn = props.getSessionTtlSeconds();
        boolean encryptToken = props.isEncryptToken();
        sessionService.saveSession(CryptoSession.builder()
                .sessionId(sessionId)
                .encKeyHex(CryptoUtils.bytesToHex(encKey))
                .macKeyHex(CryptoUtils.bytesToHex(macKey))
                .createdAt(serverTime)
                .signKeyId(sm2.getSignKeyId())
                .build());

        String signSource = String.join("\n", CryptoConstants.CANON_SESSION, sessionId,
                String.valueOf(serverTime), String.valueOf(expiresIn), String.valueOf(encryptToken));
        String signature = CryptoUtils.bytesToHex(sm2.signWithSignKey(CryptoUtils.utf8(signSource)));
        log.info("[crypto] 握手成功 sid={}", sessionId.substring(0, 8));

        return HandshakeVO.builder()
                .sessionId(sessionId)
                .serverTime(serverTime)
                .expiresIn(expiresIn)
                .encryptToken(encryptToken)
                .signature(signature)
                .build();
    }

    private boolean isActive() {
        return !props.isOff() && sm2.isAvailable();
    }

    private static ServiceException invalid() {
        return new ServiceException(CryptoErrorCode.HANDSHAKE_INVALID.getCode(),
                CryptoErrorCode.HANDSHAKE_INVALID.getMessage());
    }

    private static boolean isBlank(String s) {
        return s == null || s.trim().isEmpty();
    }
}
