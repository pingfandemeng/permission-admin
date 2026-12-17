package com.example.permission.modules.system.user.service;

import com.example.permission.common.constant.Constants;
import com.example.permission.common.exception.ServiceException;
import com.example.permission.modules.system.config.service.ConfigService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.regex.Pattern;

/**
 * 密码策略：统一校验（新增用户 / 重置密码 / 个人改密 共用同一套规则）
 * 规则：
 * 1. 长度 6~64（上限可在参数配置 sys.password.maxLength 调整）
 * 2. 不能包含空格
 * 3. 不能与用户名相同 / 包含用户名（用户名长度>=3 时）
 * 4. 不能是常见弱口令（123456、admin@123 等）
 */
@Service
@RequiredArgsConstructor
public class PasswordPolicyService {

    private static final Pattern HAS_SPACE = Pattern.compile("\\s");

    private final ConfigService configService;

    /**
     * @param password 明文密码
     * @param username 所属用户名（可空，个人改密时取当前登录名）
     */
    public void validate(String password, String username) {
        if (password == null || password.isEmpty()) {
            throw new ServiceException("密码不能为空");
        }
        int max = configService.getInt(Constants.CFG_PASSWORD_MAX_LENGTH, Constants.PASSWORD_MAX_LENGTH);
        if (max < Constants.PASSWORD_MIN_LENGTH || max > 128) {
            max = Constants.PASSWORD_MAX_LENGTH;
        }
        int len = password.length();
        if (len < Constants.PASSWORD_MIN_LENGTH || len > max) {
            throw new ServiceException("密码长度需在 " + Constants.PASSWORD_MIN_LENGTH + "~" + max + " 位之间");
        }
        if (HAS_SPACE.matcher(password).find()) {
            throw new ServiceException("密码不能包含空格");
        }
        String lower = password.toLowerCase();
        if (username != null && username.length() >= 3) {
            String u = username.toLowerCase();
            if (lower.equals(u) || lower.contains(u)) {
                throw new ServiceException("密码不能包含用户名");
            }
        }
        if (isWeak(lower)) {
            throw new ServiceException("密码过于简单，请勿使用常见弱口令");
        }
    }

    private boolean isWeak(String lower) {
        String[] weak = {"123456", "1234567", "12345678", "123456789", "1234567890",
                "111111", "000000", "666666", "888888", "abc123", "admin123", "admin@123",
                "password", "qwerty", "88888888", "a123456", "1qaz2wsx", "iloveyou"};
        for (String w : weak) {
            if (lower.equals(w)) {
                return true;
            }
        }
        // 全相同字符 / 连续数字升降序
        if (lower.chars().distinct().count() == 1) {
            return true;
        }
        return isSequential(lower);
    }

    private boolean isSequential(String s) {
        if (s.length() < 6) {
            return false;
        }
        boolean asc = true;
        boolean desc = true;
        for (int i = 1; i < s.length(); i++) {
            if (s.charAt(i) - s.charAt(i - 1) != 1) {
                asc = false;
            }
            if (s.charAt(i) - s.charAt(i - 1) != -1) {
                desc = false;
            }
        }
        return asc || desc;
    }
}
