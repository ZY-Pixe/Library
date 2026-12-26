package com.lib;

import com.lib.dto.UserImportRow;
import com.lib.dto.UserQuery;
import com.lib.dto.UserSaveRequest;
import com.lib.entity.User;
import com.lib.entity.UserRole;
import com.lib.mapper.UserMapper;
import com.lib.mapper.UserRoleMapper;
import com.lib.service.UserService;
import com.lib.vo.UserImportResult;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

/**
 * 用户管理服务测试。
 *
 * <p>重点验证：新增用户、角色分配、批量删除、Excel 导入的逐行校验。</p>
 *
 * <p>全部方法在事务中执行并在结束时回滚，不会污染数据库原始数据。</p>
 */
@SpringBootTest
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
@Transactional(rollbackFor = Exception.class)
class UserManageTest {

    @Autowired
    private UserService userService;
    @Autowired
    private UserMapper userMapper;
    @Autowired
    private UserRoleMapper userRoleMapper;

    /**
     * 新增用户：用户名唯一、角色关联写入、密码 BCrypt 加密。
     */
    @Test
    @Order(1)
    void testCreateUser() {
        UserSaveRequest request = new UserSaveRequest();
        request.setUsername("ut_u1");
        request.setCollege("计算机学院");
        request.setMajor("软件工程");
        request.setClassName("软工2201");
        request.setNickname("测试用户");
        request.setStatus(1);
        request.setRoleCodes(List.of("student"));

        var vo = userService.createUser(request);
        Assertions.assertNotNull(vo.getUserId());
        Assertions.assertEquals("ut_u1", vo.getUsername());
        Assertions.assertEquals(List.of("student"), vo.getRoleCodes());

        // 密码已加密，且与明文不匹配
        User stored = userMapper.selectById(vo.getUserId());
        Assertions.assertNotEquals("a12345678", stored.getPassword());
        Assertions.assertTrue(new BCryptPasswordEncoder().matches("a12345678", stored.getPassword()));

        // 角色关联已写入
        Long roleCount = userRoleMapper.selectCount(
                new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<UserRole>()
                        .eq(UserRole::getUserId, vo.getUserId()));
        Assertions.assertEquals(1L, roleCount);
    }

    /**
     * 用户名重复应被拒绝。
     */
    @Test
    @Order(2)
    void testDuplicateUsernameRejected() {
        UserSaveRequest request = new UserSaveRequest();
        request.setUsername("ut_dup");
        request.setCollege("计算机学院");
        request.setMajor("软件工程");
        request.setClassName("软工2201");
        request.setNickname("重复用户");
        request.setRoleCodes(List.of("student"));
        userService.createUser(request);

        UserSaveRequest dup = new UserSaveRequest();
        dup.setUsername("ut_dup");
        dup.setCollege("计算机学院");
        dup.setMajor("软件工程");
        dup.setClassName("软工2201");
        dup.setNickname("又一个");
        dup.setRoleCodes(List.of("student"));
        Assertions.assertThrows(RuntimeException.class, () -> userService.createUser(dup));
    }

    /**
     * 分配不存在的角色应被拒绝。
     */
    @Test
    @Order(3)
    void testInvalidRoleRejected() {
        UserSaveRequest request = new UserSaveRequest();
        request.setUsername("ut_badrole");
        request.setCollege("计算机学院");
        request.setMajor("软件工程");
        request.setClassName("软工2201");
        request.setNickname("错误角色");
        request.setRoleCodes(List.of("no_such_role"));
        Assertions.assertThrows(RuntimeException.class, () -> userService.createUser(request));
    }

    /**
     * 修改用户：可改昵称与角色，角色关联按新列表重建。
     */
    @Test
    @Order(4)
    void testUpdateUser() {
        UserSaveRequest request = new UserSaveRequest();
        request.setUsername("ut_u2");
        request.setCollege("计算机学院");
        request.setMajor("软件工程");
        request.setClassName("软工2201");
        request.setNickname("待改名");
        request.setStatus(1);
        request.setRoleCodes(List.of("student"));
        var created = userService.createUser(request);

        request.setUserId(created.getUserId());
        request.setNickname("已改名");
        request.setRoleCodes(List.of("super_admin"));
        var updated = userService.updateUser(request);

        Assertions.assertEquals("已改名", updated.getNickname());
        Assertions.assertEquals(List.of("super_admin"), updated.getRoleCodes());

        // 旧的角色关联已被清理，只剩新角色
        List<UserRole> relations = userRoleMapper.selectList(
                new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<UserRole>()
                        .eq(UserRole::getUserId, created.getUserId()));
        Assertions.assertEquals(1, relations.size());
    }

    /**
     * 批量删除：逻辑删除用户并清理角色关联。
     */
    @Test
    @Order(5)
    void testBatchDelete() {
        List<Long> ids = new ArrayList<>();
        for (String name : List.of("ut_del1", "ut_del2")) {
            UserSaveRequest request = new UserSaveRequest();
            request.setUsername(name);
            request.setCollege("计算机学院");
            request.setMajor("软件工程");
            request.setClassName("软工2201");
            request.setNickname(name);
            request.setRoleCodes(List.of("student"));
            ids.add(userService.createUser(request).getUserId());
        }

        int deleted = userService.batchDeleteUsers(ids);
        Assertions.assertEquals(2, deleted);

        // 逻辑删除后查不到
        for (Long id : ids) {
            Assertions.assertNull(userMapper.selectById(id));
        }
        // 角色关联也清掉了
        Long relCount = userRoleMapper.selectCount(
                new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<UserRole>()
                        .in(UserRole::getUserId, ids));
        Assertions.assertEquals(0L, relCount.longValue());
    }

    /**
     * 空列表批量删除应被拒绝。
     */
    @Test
    @Order(6)
    void testBatchDeleteEmptyRejected() {
        Assertions.assertThrows(RuntimeException.class,
                () -> userService.batchDeleteUsers(List.of()));
    }

    /**
     * 重置密码：恢复为初始密码 a12345678。
     */
    @Test
    @Order(7)
    void testResetPassword() {
        UserSaveRequest request = new UserSaveRequest();
        request.setUsername("ut_pwd");
        request.setCollege("计算机学院");
        request.setMajor("软件工程");
        request.setClassName("软工2201");
        request.setNickname("密码用户");
        request.setPassword("custom_password_1");
        request.setRoleCodes(List.of("student"));
        var created = userService.createUser(request);

        userService.resetPassword(created.getUserId());
        User stored = userMapper.selectById(created.getUserId());
        Assertions.assertTrue(new BCryptPasswordEncoder().matches("a12345678", stored.getPassword()));
    }

    /**
     * Excel 导入：合法行入库，非法行进失败明细，且不影响其他行。
     */
    @Test
    @Order(8)
    void testImportRows() {
        List<UserImportRow> rows = new ArrayList<>();

        UserImportRow ok = new UserImportRow();
        ok.setUsername("ut_imp_ok");
        ok.setCollege("计算机学院");
        ok.setMajor("软件工程");
        ok.setClassName("软工2201");
        ok.setNickname("导入成功");
        ok.setRoleCode("student");
        ok.setStatus("启用");
        rows.add(ok);

        UserImportRow badRole = new UserImportRow();
        badRole.setUsername("ut_imp_badrole");
        badRole.setCollege("计算机学院");
        badRole.setMajor("软件工程");
        badRole.setClassName("软工2201");
        badRole.setNickname("角色错");
        badRole.setRoleCode("no_such_role");
        rows.add(badRole);

        UserImportRow badStatus = new UserImportRow();
        badStatus.setUsername("ut_imp_badstatus");
        badStatus.setCollege("计算机学院");
        badStatus.setMajor("软件工程");
        badStatus.setClassName("软工2201");
        badStatus.setNickname("状态错");
        badStatus.setRoleCode("student");
        badStatus.setStatus("乱填");
        rows.add(badStatus);

        UserImportRow noName = new UserImportRow();
        noName.setUsername("");
        noName.setCollege("计算机学院");
        noName.setMajor("软件工程");
        noName.setClassName("软工2201");
        noName.setNickname("没用户名");
        noName.setRoleCode("student");
        rows.add(noName);

        UserImportResult result = userService.parseImportRows(rows);

        Assertions.assertEquals(1, result.getSuccessCount());
        Assertions.assertEquals(3, result.getFailCount());
        Assertions.assertEquals(3, result.getFailMessages().size());

        // 成功的那条真的入库了
        User imported = userMapper.selectOne(
                new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<User>()
                        .eq(User::getUsername, "ut_imp_ok"));
        Assertions.assertNotNull(imported);
    }

    /**
     * 按角色过滤查询用户。
     */
    @Test
    @Order(9)
    void testPageByRoleCode() {
        UserQuery query = new UserQuery();
        query.setRoleCode("super_admin");
        var page = userService.pageUsers(query, 1L, 10L);
        for (var vo : page.getRecords()) {
            Assertions.assertTrue(vo.getRoleCodes().contains("super_admin"));
        }
    }
}
