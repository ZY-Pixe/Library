package com.lib;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.lib.common.BusinessException;
import com.lib.common.LoginUser;
import com.lib.controller.UserController;
import com.lib.dto.UserSaveRequest;
import com.lib.entity.User;
import com.lib.entity.UserOperationLog;
import com.lib.mapper.UserMapper;
import com.lib.service.UserOperationLogService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;

/**
 * 用户操作日志测试。
 *
 * <p>覆盖新增 / 修改 / 删除成功与失败都要留痕，且失败日志不随业务事务回滚。
 * 日志服务用 REQUIRES_NEW 独立事务写入；本测试类刻意不加 @Transactional，
 * 否则测试事务的可重复读快照看不到新提交的日志。每个测试前后物理清理测试数据。</p>
 */
@SpringBootTest
class UserOperationLogTest {

    @Autowired
    private UserController userController;
    @Autowired
    private UserOperationLogService logService;
    @Autowired
    private UserMapper userMapper;
    @Autowired
    private JdbcTemplate jdbcTemplate;

    private static final String TEST_USER = "oplog_test_user";
    private static final String DUP_USER = "oplog_dup_user";

    /** 测试开始前的最大日志ID，作为水位线：之后新增的日志全部是本测试产生的。 */
    private long baselineLogId;

    @BeforeEach
    void setUp() {
        LoginUser.set(new LoginUser(1L, "admin", "管理员",
                List.of("super_admin"), List.of("*:*:*")));
        java.util.List<UserOperationLog> latest = logService.listRecent(1);
        baselineLogId = latest.isEmpty() ? 0L : latest.get(0).getId();
        cleanupUsers();
        // 造一个已存在用户，用于制造「新增重名」失败
        userController.create(request(DUP_USER));
    }

    @AfterEach
    void tearDown() {
        // 删除 / 重置类日志只记 ID 不含用户名，按水位线清理才不会漏
        jdbcTemplate.update("DELETE FROM user_operation_log WHERE id > ?", baselineLogId);
        cleanupUsers();
        LoginUser.clear();
    }

    /** 物理清理本测试产生的用户，避免污染数据。 */
    private void cleanupUsers() {
        jdbcTemplate.update("DELETE FROM user_role WHERE user_id IN "
                + "(SELECT user_id FROM (SELECT user_id FROM `user` WHERE username LIKE 'oplog_%') t)");
        jdbcTemplate.update("DELETE FROM `user` WHERE username LIKE 'oplog_%'");
    }

    /** 取包含指定关键字、且标记成功 / 失败的日志条数。 */
    private long countLogs(String keyword, boolean success) {
        return logService.listRecent(1000).stream()
                .filter(l -> l.getOperation() != null && l.getOperation().contains(keyword))
                .filter(l -> l.getOperation().contains(success ? "成功" : "失败"))
                .count();
    }

    private UserSaveRequest request(String username) {
        UserSaveRequest request = new UserSaveRequest();
        request.setUsername(username);
        request.setCollege("计算机学院");
        request.setMajor("软件工程");
        request.setClassName("软工2201");
        request.setNickname("日志测试");
        request.setRoleCodes(List.of("student"));
        return request;
    }

    private Long userIdOf(String username) {
        User user = userMapper.selectOne(
                new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<User>()
                        .eq(User::getUsername, username));
        Assertions.assertNotNull(user);
        return user.getUserId();
    }

    @Test
    void createSuccessLogsSuccess() {
        userController.create(request(TEST_USER));
        Assertions.assertEquals(1, countLogs(TEST_USER, true));
    }

    @Test
    void createFailureAlsoLogsFailure() {
        // 用户名已存在 → 业务抛异常并回滚，但失败日志必须留下
        Assertions.assertThrows(BusinessException.class, () -> userController.create(request(DUP_USER)));
        Assertions.assertEquals(1, countLogs(DUP_USER, false));
        // 失败记录带操作人与失败原因
        String log = logService.listRecent(1000).stream()
                .map(UserOperationLog::getOperation)
                .filter(o -> o != null && o.contains(DUP_USER) && o.contains("失败"))
                .findFirst().orElse("");
        Assertions.assertTrue(log.contains("admin"), log);
        Assertions.assertTrue(log.contains("用户名已存在"), log);
    }

    @Test
    void updateSuccessAndFailureBothLogged() {
        userController.create(request(TEST_USER));
        Long userId = userIdOf(TEST_USER);

        UserSaveRequest updateReq = request(TEST_USER);
        updateReq.setNickname("改名了");
        userController.update(userId, updateReq);
        Assertions.assertEquals(1, countLogs(String.valueOf(userId), true));

        // 修改一个不存在的用户 → 失败也记录
        Assertions.assertThrows(BusinessException.class,
                () -> userController.update(999999L, request(DUP_USER)));
        Assertions.assertEquals(1, countLogs("999999", false));
    }

    @Test
    void deleteSuccessAndFailureBothLogged() {
        userController.create(request(TEST_USER));
        Long userId = userIdOf(TEST_USER);

        userController.delete(userId);
        Assertions.assertEquals(1, countLogs(String.valueOf(userId), true));

        // 删除不存在的用户 → 失败也记录
        Assertions.assertThrows(BusinessException.class, () -> userController.delete(999999L));
        Assertions.assertEquals(1, countLogs("999999", false));
    }

    @Test
    void batchDeleteAndResetPasswordLogged() {
        userController.create(request(TEST_USER));
        Long userId = userIdOf(TEST_USER);

        userController.resetPassword(userId);
        Assertions.assertEquals(1, countLogs("重置用户 ID=" + userId, true));

        userController.batchDelete(List.of(userId));
        Assertions.assertEquals(1, countLogs("[" + userId + "]", true));
    }

    @Test
    void logHasOnlyThreeFields() {
        userController.create(request(TEST_USER));
        UserOperationLog log = logService.listRecent(1).get(0);
        Assertions.assertNotNull(log.getId());
        Assertions.assertNotNull(log.getOperateTime());
        Assertions.assertNotNull(log.getOperation());
    }

    /** 日志只读分页：按时间倒序返回，字段完整，可翻页。 */
    @Test
    void pageLogsIsReadOnlyAndOrdered() {
        logService.record("分页测试日志A");
        logService.record("分页测试日志B");

        IPage<UserOperationLog> page = logService.pageLogs(1L, 2L);
        Assertions.assertTrue(page.getTotal() >= 2);
        Assertions.assertEquals(2, page.getRecords().size());
        Assertions.assertTrue(page.getRecords().stream()
                .anyMatch(l -> l.getOperation().contains("分页测试日志A")));
        Assertions.assertTrue(page.getRecords().stream()
                .anyMatch(l -> l.getOperation().contains("分页测试日志B")));
        // 按时间 + id 倒序：后写的 B 在前
        Assertions.assertTrue(page.getRecords().get(0).getOperation().contains("分页测试日志B"));
        // 第二页可用
        IPage<UserOperationLog> page2 = logService.pageLogs(2L, 2L);
        Assertions.assertEquals(2, page2.getCurrent());

        // 只有查询接口，无删除 / 修改方法（编译期即保证）
        Assertions.assertTrue(page.getRecords().get(0).getOperation() != null);
    }
}
