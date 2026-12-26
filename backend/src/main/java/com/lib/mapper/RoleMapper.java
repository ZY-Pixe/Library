package com.lib.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.lib.entity.Role;
import org.apache.ibatis.annotations.Mapper;

/**
 * 角色 Mapper（RBAC 五张表之一）。
 */
@Mapper
public interface RoleMapper extends BaseMapper<Role> {
}
