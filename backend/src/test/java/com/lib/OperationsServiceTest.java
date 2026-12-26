package com.lib;

import com.lib.common.BusinessException;
import com.lib.common.LoginUser;
import com.lib.dto.ReservationQuery;
import com.lib.dto.ReservationQuery.Category;
import com.lib.service.OperationsService;
import com.lib.service.EngagementService;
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
class OperationsServiceTest {
    @Autowired OperationsService operations;
    @Autowired EngagementService engagement;
    @Autowired JdbcTemplate jdbc;
    @Autowired org.apache.ibatis.session.SqlSession sqlSession;
    @Autowired com.lib.service.ReservationService reservations;

    @AfterEach void clearLogin() { LoginUser.clear(); }

    @Test void recordsGroupByCheckInAndKeepUserScopeBeforePagination() {
        long seat = jdbc.queryForObject("SELECT MIN(seat_id) FROM seat WHERE status=1", Long.class);
        long user = 987654361L;
        LoginUser.set(new LoginUser(user, "reader", "reader", List.of("student"), List.of()));
        var date = java.time.LocalDate.of(2099, 3, 1);
        jdbc.update("""
            INSERT INTO reservation(seat_id,user_id,username,reserve_date,period,status,active_flag,checked_in_at)
            VALUES (?,?,'reader',?,'allday',1,1,NULL),
                   (?,?,'reader',?,'allday',3,NULL,NOW()),
                   (?,?,'reader',?,'allday',2,NULL,NULL),
                   (?,?,'reader',?,'allday',4,NULL,NULL),
                   (?,?,'other',?,'allday',3,NULL,NOW())
            """,seat,user,date, seat,user,date, seat,user,date, seat,user,date, seat,user+1,date);
        var query = new ReservationQuery();
        query.setReserveDate(date);
        query.setUserId(user+1);
        assertEquals(4, reservations.pageRecords(query,true).getTotal());
        assertEquals(1, reservations.pageRecords(query,false).getTotal());
        query.setUserId(null);
        assertEquals(5, reservations.pageRecords(query,false).getTotal());
        for (var entry : Map.of(Category.PENDING,1, Category.FULFILLED,3,
                Category.CANCELLED,2, Category.VIOLATION,4).entrySet()) {
            query.setCategory(entry.getKey());
            var result = reservations.pageRecords(query,true);
            assertEquals(1, result.getTotal());
            assertEquals(entry.getValue(), result.getRecords().get(0).getStatus());
        }
        long id = jdbc.queryForObject("SELECT reservation_id FROM reservation WHERE user_id=? AND active_flag=1",Long.class,user);
        jdbc.update("INSERT INTO seat_qr(seat_id,token) VALUES(?, 'record-test') ON DUPLICATE KEY UPDATE token='record-test'",seat);
        operations.act("checkin", Map.of("reservationId",id,"token","record-test"));
        // 测试共用事务，模拟签到后重新请求列表时的新会话。
        sqlSession.clearCache();
        query.setCategory(Category.PENDING);
        assertEquals(0, reservations.pageRecords(query,true).getTotal());
        query.setCategory(Category.FULFILLED);
        query.setPageSize(1L);
        var first = reservations.pageRecords(query,true);
        assertEquals(2, first.getTotal());
        var current = first.getRecords().get(0);
        assertEquals("已签到",current.getStatusName());
        operations.act("leave",Map.of("reservationId",current.getReservationId()));
        assertEquals("暂离中",reservations.pageRecords(query,true).getRecords().get(0).getStatusName());
        query.setPageNum(2L);
        assertEquals("已完成",reservations.pageRecords(query,true).getRecords().get(0).getStatusName());
        query.setReserveDate(date.plusDays(1));
        assertEquals(0, reservations.pageRecords(query,true).getTotal());
    }

    @Test void qrCheckinLeaveReturnAndCheckout() {
        long seat = jdbc.queryForObject("SELECT MIN(seat_id) FROM seat WHERE status=1", Long.class);
        long user = 987654321L;
        LoginUser.set(new LoginUser(user, "test", "test", List.of("librarian"), List.of("ops:qr")));
        String token = (String) operations.act("qr", Map.of("seatId", seat)).get("token");
        jdbc.update("INSERT INTO reservation(seat_id,user_id,username,reserve_date,period) VALUES(?,?,'test','2099-01-01','morning')",seat,user);
        long id = jdbc.queryForObject("SELECT reservation_id FROM reservation WHERE user_id=? AND active_flag=1",Long.class,user);
        LoginUser.set(new LoginUser(user,"test","test",List.of("student"),List.of()));
        assertThrows(BusinessException.class, () -> operations.act("checkin",Map.of("reservationId",id,"token","invalid")));
        operations.act("checkin",Map.of("reservationId",id,"token",token));
        operations.act("leave",Map.of("reservationId",id));
        operations.act("return",Map.of("reservationId",id));
        operations.act("checkout",Map.of("reservationId",id));
        assertEquals(3,jdbc.queryForObject("SELECT status FROM reservation WHERE reservation_id=?",Integer.class,id));
    }

    @Test void librarianCanAssistOnlyValidStudentOrTeacherBookings() {
        long seat=jdbc.queryForObject("SELECT MIN(seat_id) FROM seat WHERE status=1",Long.class);
        long student=jdbc.queryForObject("SELECT u.user_id FROM `user` u JOIN user_role ur ON ur.user_id=u.user_id JOIN role r ON r.role_id=ur.role_id WHERE r.role_code='student' LIMIT 1",Long.class);
        jdbc.update("INSERT INTO reservation(seat_id,user_id,username,reserve_date,period) VALUES(?,?,'test','2099-02-01','morning')",seat,student);
        long id=jdbc.queryForObject("SELECT reservation_id FROM reservation WHERE seat_id=? AND reserve_date='2099-02-01' AND period='morning'",Long.class,seat);
        LoginUser.set(new LoginUser(student,"test","test",List.of("student"),List.of()));
        assertThrows(BusinessException.class,()->operations.act("assisted-checkin",Map.of("reservationId",id)));
        LoginUser.set(new LoginUser(987654328L,"librarian","librarian",List.of("librarian"),List.of("ops:assistedCheckin")));
        operations.act("assisted-checkin",Map.of("reservationId",id));
        assertNotNull(jdbc.queryForObject("SELECT checked_in_at FROM reservation WHERE reservation_id=?",java.sql.Timestamp.class,id));
        assertThrows(BusinessException.class,()->operations.act("assisted-checkin",Map.of("reservationId",id)));
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM operation_audit WHERE actor_id=? AND action='assisted-checkin'",Integer.class,987654328L));
    }

    @Test void assistedCheckoutReleasesSeatAndRequiresLibrarian() {
        long seat=jdbc.queryForObject("SELECT MIN(seat_id) FROM seat WHERE status=1",Long.class);
        long student=jdbc.queryForObject("SELECT u.user_id FROM `user` u JOIN user_role ur ON ur.user_id=u.user_id JOIN role r ON r.role_id=ur.role_id WHERE r.role_code='student' LIMIT 1",Long.class);
        jdbc.update("INSERT INTO reservation(seat_id,user_id,username,reserve_date,period) VALUES(?,?,'test','2099-02-02','morning')",seat,student);
        long id=jdbc.queryForObject("SELECT reservation_id FROM reservation WHERE seat_id=? AND reserve_date='2099-02-02'",Long.class,seat);
        LoginUser.set(new LoginUser(student,"test","test",List.of("student"),List.of()));
        assertThrows(BusinessException.class,()->operations.act("assisted-checkout",Map.of("reservationId",id)));
        LoginUser.set(new LoginUser(987654329L,"librarian","librarian",List.of("librarian"),List.of("ops:assistedCheckout")));
        assertThrows(BusinessException.class,()->operations.act("assisted-checkout",Map.of("reservationId",id)));
        jdbc.update("UPDATE reservation SET checked_in_at=NOW() WHERE reservation_id=?",id);
        operations.act("assisted-checkout",Map.of("reservationId",id));
        assertEquals(3,jdbc.queryForObject("SELECT status FROM reservation WHERE reservation_id=?",Integer.class,id));
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM reservation WHERE reservation_id=? AND active_flag IS NULL",Integer.class,id));
        assertThrows(BusinessException.class,()->operations.act("assisted-checkout",Map.of("reservationId",id)));
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM operation_audit WHERE actor_id=? AND action='assisted-checkout'",Integer.class,987654329L));
    }

    @Test void leaveAndReturnAreVisibleToStudentAndManagement() {
        long seat=jdbc.queryForObject("SELECT MIN(seat_id) FROM seat WHERE status=1",Long.class);
        long user=987654330L;
        jdbc.update("INSERT INTO reservation(seat_id,user_id,username,reserve_date,period,checked_in_at) VALUES(?,?,'test','2099-02-03','morning',NOW())",seat,user);
        long id=jdbc.queryForObject("SELECT reservation_id FROM reservation WHERE user_id=? AND active_flag=1",Long.class,user);
        LoginUser.set(new LoginUser(user,"test","test",List.of("student"),List.of()));
        operations.act("leave",Map.of("reservationId",id));
        var query=new com.lib.dto.ReservationQuery();
        query.setReserveDate(java.time.LocalDate.of(2099,2,3));
        var mine=reservations.pageMyReservations(query,true).getRecords().get(0);
        assertEquals("暂离中",mine.getStatusName());
        assertNotNull(mine.getLeftUntil());
        LoginUser.set(new LoginUser(987654331L,"librarian","librarian",List.of("librarian"),List.of("reservation:listAll")));
        assertEquals("暂离中",reservations.pageMyReservations(query,false).getRecords().get(0).getStatusName());
        LoginUser.set(new LoginUser(user,"test","test",List.of("student"),List.of()));
        operations.act("return",Map.of("reservationId",id));
        var returned=reservations.pageMyReservations(query,true).getRecords().get(0);
        assertEquals("已签到",returned.getStatusName());
        assertNull(returned.getLeftUntil());
    }

    @Test void singleAndGlobalWaitlistsAllocateAutomatically() {
        long seat=jdbc.queryForObject("SELECT MIN(seat_id) FROM seat WHERE status=1",Long.class);
        var users=jdbc.queryForList("SELECT DISTINCT u.user_id FROM `user` u JOIN user_role ur ON ur.user_id=u.user_id JOIN role r ON r.role_id=ur.role_id WHERE r.role_code IN ('student','teacher') ORDER BY u.user_id LIMIT 2",Long.class);
        long waiter=users.get(0), global=users.get(1), owner=987654332L;
        var date=java.time.LocalDate.of(2099,2,4);
        jdbc.update("INSERT INTO reservation(seat_id,user_id,username,reserve_date,period) VALUES(?,?,'owner',?,'allday')",seat,owner,date);
        long id=jdbc.queryForObject("SELECT reservation_id FROM reservation WHERE user_id=? AND active_flag=1",Long.class,owner);
        var perms=List.of(com.lib.common.PermissionCodes.RESERVATION_CREATE);
        LoginUser.set(new LoginUser(waiter,"waiter","waiter",List.of("student"),perms));
        assertEquals("waiting",operations.act("wait",Map.of("seatId",seat,"date",date.toString())).get("status"));
        LoginUser.set(new LoginUser(global,"global","global",List.of("student"),perms));
        assertEquals("claimed",operations.act("wait-global",Map.of("date",date.toString())).get("status"));
        assertNotEquals(seat,jdbc.queryForObject("SELECT assigned_seat_id FROM reservation_waitlist WHERE user_id=? AND seat_id=0",Long.class,global));
        LoginUser.set(new LoginUser(owner,"owner","owner",List.of("student"),List.of()));
        reservations.cancelReservation(id);
        assertEquals("claimed",jdbc.queryForObject("SELECT status FROM reservation_waitlist WHERE user_id=? AND seat_id=?",String.class,waiter,seat));
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM user_notice WHERE user_id=? AND title='候补预约成功'",Integer.class,waiter));
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM reservation WHERE user_id=? AND seat_id=? AND active_flag=1",Integer.class,waiter,seat));
    }

    @Test void directBookingCannotSkipAnExistingQueue() {
        long seat=jdbc.queryForObject("SELECT MIN(seat_id) FROM seat WHERE status=1",Long.class);
        long waiter=jdbc.queryForObject("SELECT u.user_id FROM `user` u JOIN user_role ur ON ur.user_id=u.user_id JOIN role r ON r.role_id=ur.role_id WHERE r.role_code='student' LIMIT 1",Long.class);
        var date=java.time.LocalDate.of(2099,2,6);
        long owner=987654335L;
        jdbc.update("INSERT INTO reservation(seat_id,user_id,username,reserve_date,period,status,active_flag) VALUES(?,?,'owner',?,'allday',2,NULL)",seat,owner,date);
        jdbc.update("INSERT INTO reservation_waitlist(user_id,seat_id,reserve_date,period) VALUES(?,?,?,'allday')",waiter,seat,date);
        LoginUser.set(new LoginUser(owner,"owner","owner",List.of("student"),List.of()));
        var request=new com.lib.dto.ReservationCreateRequest();
        request.setSeatId(seat); request.setReserveDate(date);
        assertThrows(BusinessException.class,()->reservations.createReservation(request));
        assertEquals("claimed",jdbc.queryForObject("SELECT status FROM reservation_waitlist WHERE user_id=? AND seat_id=?",String.class,waiter,seat));
    }

    @Test void usersWithActiveBookingCannotJoinEitherWaitlist() {
        long seat=jdbc.queryForObject("SELECT MIN(seat_id) FROM seat WHERE status=1",Long.class);
        long user=987654336L;
        var date=java.time.LocalDate.of(2099,2,7);
        jdbc.update("INSERT INTO reservation(seat_id,user_id,username,reserve_date,period) VALUES(?,?,'test',?,'allday')",seat,user,date);
        LoginUser.set(new LoginUser(user,"test","test",List.of("student"),List.of(com.lib.common.PermissionCodes.RESERVATION_CREATE)));
        assertThrows(BusinessException.class,()->operations.act("wait",Map.of("seatId",seat,"date",date.toString())));
        assertThrows(BusinessException.class,()->operations.act("wait-global",Map.of("date",date.toString())));
        assertEquals(0,jdbc.queryForObject("SELECT COUNT(*) FROM reservation_waitlist WHERE user_id=?",Integer.class,user));
    }

    @Test void studentsCannotChangeRulesOrReadAudit() {
        LoginUser.set(new LoginUser(987654322L,"test","test",List.of("student"),List.of()));
        assertThrows(BusinessException.class, () -> operations.act("rules",Map.of()));
        assertThrows(BusinessException.class, () -> operations.list("audit"));
    }

    @Test void reminderIsSentOncePerStage() {
        long seat = jdbc.queryForObject("SELECT MIN(seat_id) FROM seat WHERE status=1", Long.class);
        long user = 987654323L;
        jdbc.update("INSERT INTO reservation(seat_id,user_id,username,reserve_date,period,created_at) VALUES(?,?,'test','2099-01-02','morning',TIMESTAMPADD(MINUTE,-6,NOW()))",seat,user);
        engagement.processCheckInDeadlines();
        engagement.processCheckInDeadlines();
        assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM user_notice WHERE user_id=? AND type='checkin'",Integer.class,user));
    }

    @Test void boardCanBeLoaded() {
        LoginUser.set(new LoginUser(987654324L,"test","test",List.of("student"),List.of()));
        assertFalse(operations.list("board").isEmpty());
    }

    @Test void repairUsesOwnReservationAndNotifiesStaff() {
        long user = 987654325L;
        long seat = jdbc.queryForObject("SELECT MIN(seat_id) FROM seat WHERE status=1",Long.class);
        jdbc.update("INSERT INTO reservation(seat_id,user_id,username,reserve_date,period) VALUES(?,?,'test','2099-01-04','morning')",seat,user);
        long id = jdbc.queryForObject("SELECT reservation_id FROM reservation WHERE user_id=? AND active_flag=1",Long.class,user);
        LoginUser.set(new LoginUser(user,"test","test",List.of("student"),List.of()));
        assertEquals(id,((Number)operations.list("repair-reservations").get(0).get("reservationId")).longValue());
        operations.act("repair",Map.of("reservationId",id,"description","座椅损坏"));
        assertEquals(seat,jdbc.queryForObject("SELECT seat_id FROM seat_repair WHERE reservation_id=? AND user_id=?",Long.class,id,user));
        int staffCount = jdbc.queryForObject("SELECT COUNT(DISTINCT u.user_id) FROM `user` u JOIN user_role ur ON ur.user_id=u.user_id JOIN role r ON r.role_id=ur.role_id WHERE u.status=1 AND u.deleted='1970-01-01 00:00:00.000' AND ur.deleted='1970-01-01 00:00:00.000' AND r.deleted='1970-01-01 00:00:00.000' AND r.status=1 AND r.role_code IN ('librarian','super_admin')",Integer.class);
        assertTrue(staffCount>0);
        int librarianCount=jdbc.queryForObject("SELECT COUNT(DISTINCT u.user_id) FROM `user` u JOIN user_role ur ON ur.user_id=u.user_id JOIN role r ON r.role_id=ur.role_id WHERE u.status=1 AND u.deleted='1970-01-01 00:00:00.000' AND ur.deleted='1970-01-01 00:00:00.000' AND r.deleted='1970-01-01 00:00:00.000' AND r.status=1 AND r.role_code='librarian'",Integer.class);
        assertEquals(librarianCount,jdbc.queryForObject("SELECT COUNT(*) FROM user_notice WHERE title='收到座位维修申报'",Integer.class));
    }

    @Test void messagesNotifyLibrarians() {
        LoginUser.set(new LoginUser(987654326L,"test","test",List.of("teacher"),List.of()));
        engagement.sendMessage(Map.of("recipientRole","librarian","category","suggestion","subject","测试建议","content","测试内容"));
        for(String role : List.of("librarian")) {
            int count=jdbc.queryForObject("SELECT COUNT(*) FROM user_notice n JOIN user_role ur ON ur.user_id=n.user_id JOIN role r ON r.role_id=ur.role_id WHERE n.title='收到学生教师留言' AND r.role_code=? AND ur.deleted='1970-01-01 00:00:00.000' AND r.deleted='1970-01-01 00:00:00.000'",Integer.class,role);
            assertTrue(count>0);
        }
        assertThrows(BusinessException.class,()->engagement.sendMessage(Map.of("recipientRole","super_admin","category","suggestion","subject","测试","content","内容")));
    }

    @Test void violationsIncludeAppealStatus() {
        long user=987654327L;
        long seat=jdbc.queryForObject("SELECT MIN(seat_id) FROM seat WHERE status=1",Long.class);
        jdbc.update("INSERT INTO reservation(seat_id,user_id,username,reserve_date,period,status,active_flag) VALUES(?,?,'test','2099-01-05','morning',4,NULL)",seat,user);
        long id=jdbc.queryForObject("SELECT reservation_id FROM reservation WHERE user_id=?",Long.class,user);
        LoginUser.set(new LoginUser(user,"test","test",List.of("student"),List.of()));
        assertNull(operations.list("violations").get(0).get("appealId"));
        operations.act("appeal",Map.of("reservationId",id,"reason","申请复核"));
        assertNotNull(operations.list("violations").get(0).get("appealId"));
    }
}
