package com.example.permission.security.crypto;

import com.example.permission.common.core.R;
import com.example.permission.common.exception.ServiceException;
import com.example.permission.modules.auth.service.RateLimitService;
import com.example.permission.security.ClientInfoHelper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

/**
 * 国密握手接口（明文，位于加密排除路径 /crypto/** 与安全白名单中）。
 * <ul>
 *   <li>GET  /crypto/handshake：返回服务端公钥 + 一次性握手 ID + SM2 签名（前端构建期固定公钥验签）；</li>
 *   <li>POST /crypto/handshake：消费握手 ID，SM2 解密 masterKey，派生会话密钥并返回签名后的会话信息。</li>
 * </ul>
 * 错误统一返回明文 R（HTTP 400，限流 429 保持现有约定），不泄露内部细节。
 */
@Slf4j
@RestController
@RequestMapping("/crypto")
@RequiredArgsConstructor
public class CryptoHandshakeController {

    private final CryptoProperties props;
    private final Sm2CryptoService sm2;
    private final CryptoSessionService sessionService;
    private final RateLimitService rateLimitService;

    @GetMapping("/handshake")
    public R<HandshakeInitVO> init(HttpServletRequest request, HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        if (!isActive()) {
            return R.ok(HandshakeInitVO.builder()
                    .enabled(false)
                    .mode(props.getMode())
                    .algorithm(props.getAlgorithm())
                    .encryptToken(false)
                    .build());
        }
        rateLimitService.checkCryptoInit(ClientInfoHelper.getClientIp(request));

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

        return R.ok(HandshakeInitVO.builder()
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
                .build());
    }

    @PostMapping("/handshake")
    public ResponseEntity<R<HandshakeVO>> submit(@RequestBody(required = false) CryptoHandshakeRequest req,
                                                 HttpServletRequest request, HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        try {
            if (!isActive()) {
                throw new ServiceException(CryptoErrorCode.HANDSHAKE_INVALID.getCode(),
                        CryptoErrorCode.HANDSHAKE_INVALID.getMessage());
            }
            rateLimitService.checkCryptoHandshake(ClientInfoHelper.getClientIp(request));

            if (req == null || isBlank(req.getHandshakeId()) || isBlank(req.getEncryptedMasterKey())
                    || isBlank(req.getClientNonce()) || req.getClientTime() == null) {
                throw new ServiceException(CryptoErrorCode.HANDSHAKE_INVALID.getCode(),
                        CryptoErrorCode.HANDSHAKE_INVALID.getMessage());
            }
            String handshakeId = req.getHandshakeId().trim().toLowerCase();
            String encryptedHex = req.getEncryptedMasterKey().trim().toLowerCase();
            if (handshakeId.length() != 64 || !CryptoUtils.isHex(handshakeId)
                    || req.getClientNonce().trim().length() != 32 || !CryptoUtils.isHex(req.getClientNonce().trim())
                    || !CryptoUtils.isHex(encryptedHex)) {
                throw new ServiceException(CryptoErrorCode.HANDSHAKE_INVALID.getCode(),
                        CryptoErrorCode.HANDSHAKE_INVALID.getMessage());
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
                throw new ServiceException(CryptoErrorCode.HANDSHAKE_INVALID.getCode(),
                        CryptoErrorCode.HANDSHAKE_INVALID.getMessage());
            }

            // SM2 解密 masterKey：必须恰好 32 字节
            byte[] masterKey;
            try {
                masterKey = sm2.decryptWithEncKey(CryptoUtils.hexToBytes(encryptedHex));
            } catch (Exception e) {
                throw new ServiceException(CryptoErrorCode.HANDSHAKE_INVALID.getCode(),
                        CryptoErrorCode.HANDSHAKE_INVALID.getMessage());
            }
            if (masterKey == null || masterKey.length != 32) {
                throw new ServiceException(CryptoErrorCode.HANDSHAKE_INVALID.getCode(),
                        CryptoErrorCode.HANDSHAKE_INVALID.getMessage());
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

            return ResponseEntity.ok(R.ok(HandshakeVO.builder()
                    .sessionId(sessionId)
                    .serverTime(serverTime)
                    .expiresIn(expiresIn)
                    .encryptToken(encryptToken)
                    .signature(signature)
                    .build()));
        } catch (ServiceException e) {
            if (CryptoErrorCode.isCryptoCode(e.getCode())) {
                return ResponseEntity.status(400).body(R.fail(e.getCode(), e.getMessage()));
            }
            throw e;
        } catch (Exception e) {
            log.warn("[crypto] 握手失败: {}", e.getMessage());
            return ResponseEntity.status(400).body(R.fail(CryptoErrorCode.HANDSHAKE_INVALID.getCode(),
                    CryptoErrorCode.HANDSHAKE_INVALID.getMessage()));
        }
    }

    private boolean isActive() {
        return !props.isOff() && sm2.isAvailable();
    }

    private static boolean isBlank(String s) {
        return s == null || s.trim().isEmpty();
    }
}
