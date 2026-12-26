package com.lib;

import com.lib.common.LoginUser;
import com.lib.util.JwtUtil;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class BookingAreaPermissionTest {
    @Autowired JdbcTemplate jdbc;
    @Autowired JwtUtil jwt;
    @Autowired MockMvc mvc;

    @Test void seatMapOptionsDoNotRequireAreaManagementPermission() throws Exception {
        long id=jdbc.queryForObject("SELECT user_id FROM `user` WHERE username='teacher' AND deleted='1970-01-01 00:00:00.000'",Long.class);
        jdbc.update("DELETE rp FROM role_permission rp JOIN role r ON r.role_id=rp.role_id JOIN permission p ON p.permission_id=rp.permission_id WHERE r.role_code='teacher' AND p.permission_code='area:list'");
        String token=jwt.generateToken(new LoginUser(id,"teacher","teacher",List.of("teacher"),List.of("seatmap:view")));
        mvc.perform(get("/api/areas/booking-options").header("Authorization","Bearer "+token))
            .andExpect(status().isOk()).andExpect(jsonPath("$.data.records[0].areaId").exists());
        mvc.perform(get("/api/areas").header("Authorization","Bearer "+token))
            .andExpect(status().isForbidden());
    }
}
