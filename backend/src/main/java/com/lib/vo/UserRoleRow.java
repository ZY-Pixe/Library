package com.lib.vo;

import lombok.Data;

/**
 * 用户-角色关联行（用于用户列表批量填充角色）。
 */
@Data
public class UserRoleRow {

    /** 用户ID */
    private Long userId;

    /** 角色编码 */
    private String roleCode;

    /** 角色名称 */
    private String roleName;
}
