package com.example.permission.modules.system.user.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 用户展示对象：绝不包含密码字段
 */
@Data
public class UserVO {

    private Long id;
    private String username;
    private String nickname;
    private String email;
    private String phone;
    private String avatar;
    private Integer status;
    private String remark;

    /** 已绑定角色ID（详情/编辑回显） */
    private List<Long> roleIds;
    /** 已绑定角色名称（列表展示） */
    private List<String> roleNames;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createTime;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime updateTime;

    /** 密码最后修改时间 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime pwdUpdateTime;

    /** 首次登录需强制改密：0 否，1 是 */
    private Integer needChangePwd;

    /** 账号是否处于登录失败锁定中（实时查询 Redis，非数据库字段） */
    private Boolean locked;

    /** 锁定剩余秒数 */
    private Long lockRemainSeconds;
}
