package com.example.permission.modules.auth.service;

import com.example.permission.modules.auth.vo.OnlineUserVO;
import com.example.permission.security.TokenService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

/**
 * 在线会话业务
 */
@Service
@RequiredArgsConstructor
public class OnlineUserService {

    private final TokenService tokenService;

    /**
     * 在线会话列表（最多 500 条）
     */
    public List<OnlineUserVO> list() {
        List<TokenService.OnlineSession> sessions = tokenService.listOnlineSessions(500);
        List<OnlineUserVO> result = new ArrayList<>();
        for (TokenService.OnlineSession s : sessions) {
            OnlineUserVO vo = new OnlineUserVO();
            vo.setTokenId(s.getTokenId());
            vo.setUserId(s.getUserId());
            vo.setUsername(s.getUsername());
            vo.setNickname(s.getNickname());
            vo.setLoginTime(s.getLoginTime());
            vo.setLastActiveTime(s.getLastActiveTime());
            vo.setRemainSeconds(s.getRemainSeconds() == null ? 0 : s.getRemainSeconds());
            vo.setCurrent(false);
            result.add(vo);
        }
        return result;
    }

    /**
     * 强制某个会话下线
     *
     * @return 被下线会话的用户ID，会话不存在返回 null
     */
    public Long forceLogout(String tokenId) {
        return tokenService.removeSessionByJti(tokenId);
    }
}
