package com.example.permission.security.crypto;

import com.example.permission.common.core.R;
import com.example.permission.common.exception.ServiceException;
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

    private final CryptoHandshakeService handshakeService;

    @GetMapping("/handshake")
    public R<HandshakeInitVO> init(HttpServletRequest request, HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        return R.ok(handshakeService.init(ClientInfoHelper.getClientIp(request)));
    }

    @PostMapping("/handshake")
    public ResponseEntity<R<HandshakeVO>> submit(@RequestBody(required = false) CryptoHandshakeRequest req,
                                                 HttpServletRequest request, HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        try {
            return ResponseEntity.ok(R.ok(handshakeService.submit(req, ClientInfoHelper.getClientIp(request))));
        } catch (ServiceException e) {
            if (CryptoErrorCode.isCryptoCode(e.getCode())) {
                return ResponseEntity.status(400).body(R.fail(e.getCode(), e.getMessage()));
            }
            // 429 限流保持既有约定：交给全局异常处理器返回 code=429 的业务失败（HTTP 200，同旧版行为）
            throw e;
        } catch (Exception e) {
            // 兜底：Redis 写会话失败、SM2 签名异常等非业务异常统一收敛为协议错误（HTTP 400 + 5001），
            // 不泄露内部细节，也不让前端收到 HTTP 200 + "系统异常" 而无法触发重试
            log.warn("[crypto] 握手失败: {}", e.getMessage());
            return ResponseEntity.status(400).body(R.fail(CryptoErrorCode.HANDSHAKE_INVALID.getCode(),
                    CryptoErrorCode.HANDSHAKE_INVALID.getMessage()));
        }
    }
}
