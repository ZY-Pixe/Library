package com.lib.vo;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 用户列表 / 详情返回对象。
 */
@Data
public class UserVO {

    /** 用户ID */
    private Long userId;

    /** 登录用户名 */
    private String username;

    /** 昵称 */
    private String nickname;

    /** 学院 */
    private String college;

    /** 专业 */
    private String major;

    /** 班级 */
    private String className;

    /** 头像地址 */
    private String avatar;

    /** 状态：1=启用 0=禁用 */
    private Integer status;

    /** 最后登录时间 */
    private LocalDateTime lastLoginAt;

    /** 创建时间 */
    private LocalDateTime createdAt;

    /** 拥有的角色编码列表 */
    private List<String> roleCodes;

    /** 拥有的角色名称列表 */
    private List<String> roleNames;
}
