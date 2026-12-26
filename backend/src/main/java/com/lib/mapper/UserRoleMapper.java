package com.lib.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.lib.entity.UserRole;
import org.apache.ibatis.annotations.Mapper;

/**
 * 用户-角色关联 Mapper（RBAC 五张表之一）。
 */
@Mapper
public interface UserRoleMapper extends BaseMapper<UserRole> {
}
