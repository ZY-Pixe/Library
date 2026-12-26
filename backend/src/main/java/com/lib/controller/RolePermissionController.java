package com.lib.controller;

import com.lib.common.Result;
import com.lib.common.LoginUser;
import com.lib.common.BusinessException;
import com.lib.config.RequirePermission;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/role-permissions")
@RequirePermission("role:assignPermission")
@RequiredArgsConstructor
public class RolePermissionController {
    private final JdbcTemplate jdbc;

    private void requireSuperAdmin() {
        if (!LoginUser.require().hasRole("super_admin")) throw new BusinessException(403,"仅超级管理员可配置权限");
    }

    @GetMapping
    public Result<Map<String,Object>> get() {
        requireSuperAdmin();
        return Result.success(Map.of(
            "roles", jdbc.queryForList("SELECT role_id id,role_code code,role_name name FROM role WHERE status=1 AND deleted='1970-01-01 00:00:00.000' ORDER BY sort"),
            "permissions", jdbc.queryForList("SELECT permission_code code,permission_name name,module,type FROM permission WHERE status=1 AND deleted='1970-01-01 00:00:00.000' ORDER BY sort"),
            "grants", jdbc.queryForList("SELECT rp.role_id roleId,p.permission_code code FROM role_permission rp JOIN permission p ON p.permission_id=rp.permission_id WHERE rp.deleted='1970-01-01 00:00:00.000' AND p.deleted='1970-01-01 00:00:00.000'")
        ));
    }

    @PutMapping("/{roleId}")
    @Transactional
    public Result<Void> update(@PathVariable long roleId, @RequestBody List<String> codes) {
        requireSuperAdmin();
        List<String> roles=jdbc.queryForList("SELECT role_code FROM role WHERE role_id=? AND status=1 AND deleted='1970-01-01 00:00:00.000' FOR UPDATE",String.class,roleId);
        if(roles.isEmpty() || !List.of("student","teacher","librarian").contains(roles.get(0)))
            throw new BusinessException(400,"该角色权限不可修改");
        if(codes == null || codes.size()>300 || codes.stream().anyMatch(c -> c==null || c.equals("*:*:*") || c.startsWith("role:") || c.equals("user:assignRole")))
            throw new BusinessException(400,"包含不可分配的权限");
        List<String> valid=jdbc.queryForList("SELECT permission_code FROM permission WHERE status=1 AND deleted='1970-01-01 00:00:00.000'",String.class);
        if(!valid.containsAll(codes)) throw new BusinessException(400,"权限不存在");
        jdbc.update("DELETE FROM role_permission WHERE role_id=?",roleId);
        for(String code : codes.stream().distinct().toList())
            jdbc.update("INSERT INTO role_permission(role_id,permission_id) SELECT ?,permission_id FROM permission WHERE permission_code=? AND deleted='1970-01-01 00:00:00.000'",roleId,code);
        jdbc.update("INSERT INTO operation_audit(actor_id,action,detail) VALUES(?,'role-permissions',?)",LoginUser.require().getUserId(),"更新角色 "+roles.get(0));
        return Result.success();
    }
}
