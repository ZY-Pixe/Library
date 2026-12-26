package com.lib.controller;

import com.lib.common.PermissionCodes;
import com.lib.common.Result;
import com.lib.config.RequireLogin;
import com.lib.config.RequirePermission;
import com.lib.service.UserOperationLogService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 用户操作日志查看接口（只读）。
 *
 * <p>独立映射到 {@code /api/user-operation-logs}，刻意不放进 {@code /api/users}
 * 下，避免被 {@code /api/users/{userId}} 抢先匹配成 userId 而报类型转换错误。
 * 日志只增不改不删，本 Controller 只提供分页查询，没有任何删除 / 修改接口。</p>
 */
@RestController
@RequestMapping("/api/user-operation-logs")
@RequiredArgsConstructor
@RequireLogin
public class UserOperationLogController {

    private final UserOperationLogService operationLogService;

    /**
     * 分页查询操作日志（按操作时间倒序）。
     *
     * <p>有用户查询权限的角色（图书管理员、超级管理员）均可查看。</p>
     */
    @RequirePermission(PermissionCodes.USER_LIST)
    @GetMapping
    public Result<?> page(
            @RequestParam(defaultValue = "1") Long pageNum,
            @RequestParam(defaultValue = "10") Long pageSize) {
        return Result.success(operationLogService.pageLogs(pageNum, pageSize));
    }
}
