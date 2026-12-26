package com.lib.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.lib.entity.RolePermission;
import org.apache.ibatis.annotations.Mapper;

/**
 * 角色-权限关联 Mapper（RBAC 五张表之一）。
 */
@Mapper
public interface RolePermissionMapper extends BaseMapper<RolePermission> {
}
