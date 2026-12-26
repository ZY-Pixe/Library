package com.lib.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.lib.entity.Permission;
import org.apache.ibatis.annotations.Mapper;

/**
 * 权限 Mapper（RBAC 五张表之一）。
 */
@Mapper
public interface PermissionMapper extends BaseMapper<Permission> {
}
