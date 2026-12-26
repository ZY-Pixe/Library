package com.lib.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 权限实体，对应表 permission（RBAC 五张表之一）。
 *
 * <p>permission_code 与 {@code @RequirePermission} 注解的值一一对应，
 * 一个权限码可以同时用于后端接口校验和前端菜单 / 按钮显隐。</p>
 */
@Data
@TableName("permission")
public class Permission implements Serializable {

    /** 权限ID */
    @TableId(value = "permission_id", type = IdType.AUTO)
    private Long permissionId;

    /** 权限码，如 building:add */
    private String permissionCode;

    /** 权限名称 */
    private String permissionName;

    /** 所属模块 */
    private String module;

    /** 类型：menu=菜单 button=按钮 api=接口 */
    private String type;

    /** 父权限ID，0=顶级 */
    private Long parentId;

    /** 显示顺序 */
    private Integer sort;

    /** 状态：1=启用 0=禁用 */
    private Integer status;

    /** 创建时间 */
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    /** 更新时间 */
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;

    /** 逻辑删除标记 */
    @TableLogic(value = "'1970-01-01 00:00:00.000'", delval = "now(3)")
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime deleted;
}
