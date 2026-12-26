package com.lib;

import com.lib.common.BusinessException;
import com.lib.common.LoginUser;
import com.lib.controller.RolePermissionController;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Transactional
class RolePermissionManagementTest {
    @Autowired RolePermissionController controller;
    @Autowired JdbcTemplate jdbc;
    @AfterEach void clear() { LoginUser.clear(); }

    @Test void onlySuperAdminCanManagePermissions() {
        LoginUser.set(new LoginUser(1L,"test","test",List.of("librarian"),List.of()));
        assertThrows(BusinessException.class,controller::get);
    }

    @Test void superAdminCanUpdateLibrarianPermissions() {
        LoginUser.set(new LoginUser(1L,"test","test",List.of("super_admin"),List.of("*:*:*")));
        long role=jdbc.queryForObject("SELECT role_id FROM role WHERE role_code='librarian' AND deleted='1970-01-01 00:00:00.000'",Long.class);
        controller.update(role,List.of("ops:repairs","reservation:listAll"));
        assertEquals(2,jdbc.queryForObject("SELECT COUNT(*) FROM role_permission WHERE role_id=?",Integer.class,role));
    }
}
