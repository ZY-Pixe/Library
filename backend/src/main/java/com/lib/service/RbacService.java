package com.lib.service;

import java.util.List;

/**
 * RBAC 权限查询服务。
 *
 * <p>基于五张表（user / role / permission / user_role / role_permission）
 * 把「用户 → 角色 → 权限」的关联一次性解析成角色编码和权限编码列表。</p>
 */
public interface RbacService {

    /**
     * 查询用户拥有的角色编码列表。
     */
    List<String> listRoleCodes(Long userId);

    /**
     * 查询用户拥有的权限编码列表（多角色已去重）。
     */
    List<String> listPermissionCodes(Long userId);
}
