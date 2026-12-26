package com.lib.vo;

import lombok.Data;

/**
 * 角色信息。
 */
@Data
public class RoleVO {

    /** 角色ID */
    private Long roleId;

    /** 角色编码：teacher / student / librarian / super_admin */
    private String roleCode;

    /** 角色名称 */
    private String roleName;

    /** 角色说明 */
    private String description;

    /** 状态：1=启用 0=禁用 */
    private Integer status;
}
