package com.lib.controller;

import com.lib.common.LoginUser;
import com.lib.common.PermissionCodes;
import com.lib.common.Result;
import com.lib.config.RequireLogin;
import com.lib.config.RequirePermission;
import com.lib.dto.UserQuery;
import com.lib.dto.UserSaveRequest;
import com.lib.service.UserOperationLogService;
import com.lib.service.UserService;
import com.lib.vo.RoleVO;
import com.lib.vo.UserImportResult;
import com.lib.vo.UserVO;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * 用户管理接口。
 *
 * <p>所有接口都需要登录 + 对应权限码；user:* 权限只分配给超级管理员。</p>
 *
 * <p>用户的新增 / 修改 / 删除（含批量删除、重置密码、Excel 导入）无论成功失败
 * 都会记录一条操作日志。日志在 Controller 层统一包裹：业务方法抛异常回滚后，
 * 仍由独立事务把失败原因写进日志表。</p>
 */
@RestController
@RequestMapping("/api/users")
@RequiredArgsConstructor
@RequireLogin
public class UserController {

    private final UserService userService;
    private final UserOperationLogService operationLogService;

    /**
     * 分页查询用户。
     */
    @RequirePermission(PermissionCodes.USER_LIST)
    @GetMapping
    public Result<?> page(UserQuery query,
                          @RequestParam(defaultValue = "1") Long pageNum,
                          @RequestParam(defaultValue = "10") Long pageSize) {
        return Result.success(userService.pageUsers(query, pageNum, pageSize));
    }

    /**
     * 查询全部角色，供分配角色时选择。
     */
    @RequirePermission(PermissionCodes.USER_LIST)
    @GetMapping("/roles")
    public Result<List<RoleVO>> roles() {
        return Result.success(userService.listAllRoles());
    }

    /**
     * 用户详情。
     */
    @RequirePermission(PermissionCodes.USER_LIST)
    @GetMapping("/{userId:\\d+}")
    public Result<UserVO> detail(@PathVariable Long userId) {
        return Result.success(userService.getUserDetail(userId));
    }

    /**
     * 新增用户。
     */
    @RequirePermission(PermissionCodes.USER_ADD)
    @PostMapping
    public Result<UserVO> create(@Valid @RequestBody UserSaveRequest request) {
        return Result.success("新增用户成功",
                record("新增用户 " + request.getUsername(), () -> userService.createUser(request)));
    }

    /**
     * 修改用户。
     */
    @RequirePermission(PermissionCodes.USER_EDIT)
    @PutMapping("/{userId:\\d+}")
    public Result<UserVO> update(@PathVariable Long userId,
                                 @Valid @RequestBody UserSaveRequest request) {
        request.setUserId(userId);
        return Result.success("修改用户成功",
                record("修改用户 ID=" + userId + "（" + request.getUsername() + "）",
                        () -> userService.updateUser(request)));
    }

    /**
     * 删除用户（逻辑删除）。
     */
    @RequirePermission(PermissionCodes.USER_DELETE)
    @DeleteMapping("/{userId:\\d+}")
    public Result<Void> delete(@PathVariable Long userId) {
        recordVoid("删除用户 ID=" + userId, () -> userService.deleteUser(userId));
        return Result.success("删除用户成功", null);
    }

    /**
     * 批量删除用户（逻辑删除）。
     *
     * @param userIds 用户ID数组
     */
    @RequirePermission(PermissionCodes.USER_BATCH_DELETE)
    @DeleteMapping("/batch")
    public Result<Integer> batchDelete(@RequestBody List<Long> userIds) {
        int count = record("批量删除用户 " + userIds, () -> userService.batchDeleteUsers(userIds));
        return Result.success("已删除 " + count + " 个用户", count);
    }

    /**
     * 重置用户密码为初始密码 a12345678。
     */
    @RequirePermission(PermissionCodes.USER_RESET_PWD)
    @PostMapping("/{userId:\\d+}/reset-password")
    public Result<Void> resetPassword(@PathVariable Long userId) {
        recordVoid("重置用户 ID=" + userId + " 的密码", () -> userService.resetPassword(userId));
        return Result.success("密码已重置为初始密码", null);
    }

    /**
     * Excel 批量导入用户。
     *
     * @param file 上传的 .xlsx 文件
     */
    @RequirePermission(PermissionCodes.USER_IMPORT)
    @PostMapping("/import")
    public Result<UserImportResult> importExcel(@RequestParam("file") MultipartFile file) {
        UserImportResult result = record("Excel 导入用户", () -> userService.importFromExcel(file),
                r -> "Excel 导入用户：成功 " + r.getSuccessCount() + " 条，失败 " + r.getFailCount() + " 条");
        return Result.success(
                "导入完成：成功 " + result.getSuccessCount() + " 条，失败 " + result.getFailCount() + " 条",
                result);
    }

    // ==================== 操作日志 ====================

    /** 有返回值的写操作：成功记成功，抛异常记失败后原样抛出。 */
    private <T> T record(String action, Supplier<T> supplier) {
        return record(action, supplier, r -> action + " 成功");
    }

    /** 可自定义成功描述的写操作（如导入带上成功 / 失败条数）。 */
    private <T> T record(String action, Supplier<T> supplier, Function<T, String> successText) {
        try {
            T result = supplier.get();
            writeLog(successText.apply(result));
            return result;
        } catch (RuntimeException e) {
            writeLog(action + " 失败：" + rootMessage(e));
            throw e;
        }
    }

    /** 无返回值的写操作。 */
    private void recordVoid(String action, Runnable runnable) {
        try {
            runnable.run();
            writeLog(action + " 成功");
        } catch (RuntimeException e) {
            writeLog(action + " 失败：" + rootMessage(e));
            throw e;
        }
    }

    /**
     * 真正落日志：日志写入失败不能影响主流程，所以吞掉异常。
     * 操作人取当前登录用户，未取到时记为「未知用户」。
     */
    private void writeLog(String detail) {
        try {
            LoginUser login = LoginUser.current();
            String operator = login == null || login.getUsername() == null
                    ? "未知用户" : login.getUsername();
            operationLogService.record(operator + " " + detail);
        } catch (Exception ignored) {
            // 审计日志写入失败不应让已成功的业务操作变成失败
        }
    }

    /** 取最根本的异常提示，避免拿到「事务回滚」之类的包装信息。 */
    private String rootMessage(Throwable e) {
        Throwable cursor = e;
        while (cursor.getCause() != null) {
            cursor = cursor.getCause();
        }
        String message = cursor.getMessage();
        return message == null || message.isBlank() ? cursor.getClass().getSimpleName() : message;
    }
}
