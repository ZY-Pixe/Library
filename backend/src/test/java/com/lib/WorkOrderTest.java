package com.lib;

import com.lib.common.BusinessException;
import com.lib.common.LoginUser;
import com.lib.service.EngagementService;
import com.lib.service.WorkOrderService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Transactional
class WorkOrderTest {
    @Autowired WorkOrderService work;
    @Autowired EngagementService engagement;
    @Autowired JdbcTemplate jdbc;
    @AfterEach void clear() { LoginUser.clear(); }

    @Test void librarianHandlesAndSupervisorReviews() {
        LoginUser.set(new LoginUser(987650001L,"student","student",List.of("student"),List.of()));
        engagement.sendMessage(Map.of("recipientRole","librarian","category","suggestion","subject","流程测试","content","建议"));
        long id=jdbc.queryForObject("SELECT message_id FROM student_message WHERE sender_id=? AND subject=?",Long.class,987650001L,"流程测试");
        LoginUser.set(new LoginUser(987650002L,"librarian","librarian",List.of("librarian"),List.of("engagement:messages")));
        work.claim("message",id);
        work.progress("message",id,"正在核实");
        work.report("message",id,"需要主管关注");
        engagement.reply(id,"处理完成");
        @SuppressWarnings("unchecked") List<Map<String,Object>> history=(List<Map<String,Object>>)work.list("history",1,100,null).get("rows");
        assertTrue(history.stream().anyMatch(r->((Number)r.get("id")).longValue()==id && "message".equals(r.get("kind"))));
        LoginUser.set(new LoginUser(987650003L,"super","super",List.of("super_admin"),List.of("*:*:*")));
        assertEquals(4,work.events("message",id).size());
        long report=jdbc.queryForObject("SELECT id FROM work_report WHERE kind='message' AND item_id=?",Long.class,id);
        work.respond(report,"收到");
        assertEquals(5,work.events("message",id).size());
    }

    @Test void supervisorCannotHandleDirectly() {
        LoginUser.set(new LoginUser(987650003L,"super","super",List.of("super_admin"),List.of("*:*:*")));
        assertThrows(BusinessException.class,()->work.claim("message",1));
        assertThrows(BusinessException.class,()->engagement.reply(1,"回复"));
    }
}
