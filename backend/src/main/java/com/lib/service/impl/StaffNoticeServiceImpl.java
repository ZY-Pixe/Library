package com.lib.service.impl;

import com.lib.service.StaffNoticeService;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class StaffNoticeServiceImpl implements StaffNoticeService {
    private final JdbcTemplate jdbc;

    @Override
    public void send(String title, String content) {
        sendToRole("librarian",title,content);
        sendToRole("super_admin",title,content);
    }

    @Override
    public void sendToRole(String role, String title, String content) {
        jdbc.update("""
            INSERT INTO user_notice(user_id,type,title,content)
            SELECT DISTINCT u.user_id,'message',?,?
            FROM `user` u
            JOIN user_role ur ON ur.user_id=u.user_id
            JOIN role r ON r.role_id=ur.role_id
            WHERE u.status=1 AND u.deleted='1970-01-01 00:00:00.000'
              AND ur.deleted='1970-01-01 00:00:00.000'
              AND r.deleted='1970-01-01 00:00:00.000' AND r.status=1
              AND r.role_code=?
            """, title, content, role);
    }
}
