package com.lib.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.lib.entity.User;
import com.lib.vo.UserRoleRow;
import com.lib.vo.UserVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 用户 Mapper。
 *
 * <p>RBAC 五表联表查询集中放在这里：登录时一次取出用户的角色编码与权限编码，
 * 避免「查用户 → 查角色 → 逐个角色查权限」的 N+1 查询。
 * 原生 SQL 不会自动追加逻辑删除条件，需显式过滤 deleted 与 status。</p>
 */
@Mapper
public interface UserMapper extends BaseMapper<User> {

    /**
     * 查询用户拥有的角色编码列表：user → user_role → role。
     */
    @Select("""
            SELECT r.role_code
            FROM role r
            JOIN user_role ur ON ur.role_id = r.role_id
            WHERE ur.user_id = #{userId}
              AND ur.deleted = '1970-01-01 00:00:00.000'
              AND r.deleted = '1970-01-01 00:00:00.000'
              AND r.status = 1
            ORDER BY r.sort
            """)
    List<String> listRoleCodesByUserId(@Param("userId") Long userId);

    /**
     * 查询用户拥有的权限编码列表：user → user_role → role_permission → permission。
     *
     * <p>一个用户可能有多个角色，权限可能重复，用 GROUP BY 去重。
     * MySQL 8 开启 ONLY_FULL_GROUP_BY 时，{@code SELECT DISTINCT ... ORDER BY p.sort}
     * 会报 3065（ORDER BY 列不在 SELECT 列表中），因此用 {@code MIN(p.sort)} 排序。</p>
     */
    @Select("""
            SELECT p.permission_code
            FROM permission p
            JOIN role_permission rp ON rp.permission_id = p.permission_id
            JOIN user_role ur ON ur.role_id = rp.role_id
            WHERE ur.user_id = #{userId}
              AND ur.deleted = '1970-01-01 00:00:00.000'
              AND rp.deleted = '1970-01-01 00:00:00.000'
              AND p.deleted = '1970-01-01 00:00:00.000'
              AND p.status = 1
            GROUP BY p.permission_code
            ORDER BY MIN(p.sort)
            """)
    List<String> listPermissionCodesByUserId(@Param("userId") Long userId);

    /**
     * 批量查询多个用户的角色（用户 → 角色）。
     *
     * <p>用于用户列表一次性填充角色，避免逐个用户查角色的 N+1 查询。</p>
     */
    @Select("""
            <script>
            SELECT ur.user_id AS userId, r.role_code AS roleCode, r.role_name AS roleName
            FROM user_role ur
            JOIN role r ON r.role_id = ur.role_id
            WHERE ur.deleted = '1970-01-01 00:00:00.000'
              AND r.deleted = '1970-01-01 00:00:00.000'
              AND ur.user_id IN
              <foreach collection="userIds" item="id" open="(" separator="," close=")">
                #{id}
              </foreach>
            ORDER BY ur.user_id, r.sort
            </script>
            """)
    List<UserRoleRow> listRoleRowsByUserIds(@Param("userIds") List<Long> userIds);

    /**
     * 按用户名批量查询用户（用于 Excel 导入时判重）。
     */
    @Select("""
            <script>
            SELECT user_id AS userId, username AS username FROM `user`
            WHERE deleted = '1970-01-01 00:00:00.000'
              AND username IN
              <foreach collection="usernames" item="name" open="(" separator="," close=")">
                #{name}
              </foreach>
            </script>
            """)
    List<UserVO> listExistingByUsernames(@Param("usernames") List<String> usernames);

    /**
     * 按角色编码查询用户ID（用于用户列表按角色过滤）。
     *
     * <p>一条联表 SQL 解决，避免「查关联表 → 逐条查角色 → 逐条查用户」的 N+1。</p>
     */
    @Select("""
            SELECT DISTINCT ur.user_id
            FROM user_role ur
            JOIN role r ON r.role_id = ur.role_id
            WHERE ur.deleted = '1970-01-01 00:00:00.000'
              AND r.deleted = '1970-01-01 00:00:00.000'
              AND r.role_code = #{roleCode}
            """)
    List<Long> listUserIdsByRoleCode(@Param("roleCode") String roleCode);
}
