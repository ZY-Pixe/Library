package com.lib.dto;

import lombok.Data;

/**
 * 用户查询条件。
 */
@Data
public class UserQuery {

    /** 用户名 / 昵称 关键字 */
    private String keyword;

    /** 学院（模糊匹配），null / 空 = 全部 */
    private String college;

    /** 专业（模糊匹配），null / 空 = 全部 */
    private String major;

    /** 班级（模糊匹配），null / 空 = 全部 */
    private String className;

    /** 状态：1=启用 0=禁用，null=全部 */
    private Integer status;

    /** 按角色编码过滤 */
    private String roleCode;
}
