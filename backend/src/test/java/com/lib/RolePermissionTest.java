package com.lib;

import com.lib.common.PermissionCodes;
import com.lib.common.RoleCodes;
import com.lib.dto.UserSaveRequest;
import com.lib.entity.User;
import com.lib.mapper.UserMapper;
import com.lib.service.UserService;
import com.lib.vo.RoleVO;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 四种身份的权限矩阵测试。
 *
 * <p>按 db/rbac.sql 的角色-权限配置，通过真实 RBAC 联表查询验证：
 * 教师 / 学生可预约座位但不能管理；图书管理员可处理预约和维修、只读查询用户，
 * 但不能增删改用户；超级管理员拥有全部权限；后端拒绝给一个用户分配多个角色。</p>
 *
 * <p>全部方法在事务中执行并回滚，不会污染数据库。</p>
 */
@SpringBootTest
@Transactional(rollbackFor = Exception.class)
class RolePermissionTest {

    @Autowired
    private UserService userService;
    @Autowired
    private UserMapper userMapper;

    /** 建一个带指定角色的临时用户，返回其权限编码列表。 */
    private List<String> permissionsOf(String username, String... roleCodes) {
        UserSaveRequest request = new UserSaveRequest();
        request.setUsername(username);
        request.setCollege("计算机学院");
        request.setMajor("软件工程");
        request.setClassName("软工2201");
        request.setNickname(username);
        request.setRoleCodes(List.of(roleCodes));
        Long userId = userService.createUser(request).getUserId();
        return userMapper.listPermissionCodesByUserId(userId);
    }

    /** 系统只提供四种身份，旧 admin / user 角色不再对外可见。 */
    @Test
    void shouldOnlyExposeFourRoles() {
        List<String> codes = userService.listAllRoles().stream()
                .map(RoleVO::getRoleCode)
                .toList();

        Assertions.assertTrue(codes.containsAll(List.of(
                RoleCodes.TEACHER, RoleCodes.STUDENT,
                RoleCodes.LIBRARIAN, RoleCodes.SUPER_ADMIN)));
        Assertions.assertFalse(codes.contains("admin"));
        Assertions.assertFalse(codes.contains("user"));
    }

    /** 教师：可预约、可查看空间，不能维护空间、不能管用户。 */
    @Test
    void teacherCanReserveButCannotManage() {
        List<String> perms = permissionsOf("rt_teacher", RoleCodes.TEACHER);

        Assertions.assertTrue(perms.contains(PermissionCodes.RESERVATION_CREATE));
        Assertions.assertTrue(perms.contains(PermissionCodes.RESERVATION_CANCEL));
        Assertions.assertTrue(perms.contains(PermissionCodes.SEATMAP_VIEW));
        Assertions.assertTrue(perms.contains(PermissionCodes.BUILDING_LIST));
        Assertions.assertFalse(perms.contains(PermissionCodes.SEAT_ADD));
        Assertions.assertFalse(perms.contains(PermissionCodes.USER_LIST));
        Assertions.assertFalse(perms.contains(PermissionCodes.ALL));
    }

    /** 学生：与教师完全相同的权限。 */
    @Test
    void studentHasSamePermissionsAsTeacher() {
        List<String> teacher = permissionsOf("rt_t2", RoleCodes.TEACHER);
        List<String> student = permissionsOf("rt_s2", RoleCodes.STUDENT);

        Assertions.assertEquals(teacher, student);
        Assertions.assertTrue(student.contains(PermissionCodes.RESERVATION_CREATE));
        Assertions.assertFalse(student.contains(PermissionCodes.USER_ADD));
    }

    /** 图书管理员负责日常运营，空间结构和用户写权限归超级管理员。 */
    @Test
    void librarianCanManageOperationsButCannotModifySpace() {
        List<String> perms = permissionsOf("rt_librarian", RoleCodes.LIBRARIAN);

        Assertions.assertTrue(perms.contains(PermissionCodes.RESERVATION_CREATE));
        for (String module : List.of("building","floor","area","seat")) {
            for (String action : List.of("add","edit","delete"))
                Assertions.assertFalse(perms.contains(module+":"+action));
        }
        Assertions.assertTrue(perms.containsAll(List.of("ops:repairs","ops:appeals","ops:qr","ops:reports","engagement:messages","engagement:publish")));
        Assertions.assertFalse(perms.contains("ops:rules"));
        Assertions.assertTrue(perms.contains(PermissionCodes.RESERVATION_LIST_ALL));
        Assertions.assertTrue(perms.contains(PermissionCodes.RESERVATION_CANCEL_ANY));
        Assertions.assertTrue(perms.contains(PermissionCodes.USER_VIEW));
        Assertions.assertTrue(perms.contains(PermissionCodes.USER_LIST));
        Assertions.assertFalse(perms.contains(PermissionCodes.USER_ADD));
        Assertions.assertFalse(perms.contains(PermissionCodes.ROLE_ASSIGN_PERMISSION));
        Assertions.assertFalse(perms.contains(PermissionCodes.ALL));
    }

    /** 超级管理员：通配权限 + 用户增删改查 + 角色授权。 */
    @Test
    void superAdminHasAllPermissions() {
        List<String> perms = permissionsOf("rt_super", RoleCodes.SUPER_ADMIN);

        Assertions.assertTrue(perms.contains(PermissionCodes.ALL));
        Assertions.assertTrue(perms.contains(PermissionCodes.USER_VIEW));
        Assertions.assertTrue(perms.contains(PermissionCodes.USER_ADD));
        Assertions.assertTrue(perms.contains(PermissionCodes.USER_EDIT));
        Assertions.assertTrue(perms.contains(PermissionCodes.USER_DELETE));
        Assertions.assertTrue(perms.contains(PermissionCodes.USER_BATCH_DELETE));
        Assertions.assertTrue(perms.contains(PermissionCodes.USER_IMPORT));
        Assertions.assertTrue(perms.contains(PermissionCodes.ROLE_ASSIGN_PERMISSION));
    }

    /** 一个用户只能有一个角色，后端拒绝一次传入多个角色。 */
    @Test
    void shouldRejectMultipleRoles() {
        UserSaveRequest request = new UserSaveRequest();
        request.setUsername("rt_multi_role");
        request.setCollege("计算机学院");
        request.setMajor("软件工程");
        request.setClassName("软工2201");
        request.setNickname("多角色");
        request.setRoleCodes(List.of(RoleCodes.LIBRARIAN, RoleCodes.STUDENT));

        Assertions.assertThrows(RuntimeException.class, () -> userService.createUser(request));
        Assertions.assertNull(userMapper.selectOne(
                new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<User>()
                        .eq(User::getUsername, "rt_multi_role")));
    }
}
