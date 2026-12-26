package com.lib;

import com.lib.common.LoginUser;
import com.lib.common.PermissionCodes;
import com.lib.dto.ReservationCreateRequest;
import com.lib.entity.Reservation;
import com.lib.entity.Seat;
import com.lib.mapper.ReservationMapper;
import com.lib.mapper.SeatMapper;
import com.lib.service.ReservationService;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

/**
 * 座位预约业务规则测试。
 *
 * <p>重点验证「一个用户同时只能预约一个座位」这条约束：
 * 应用层先查后插给出友好提示，数据库唯一索引 uk_user_active 兜底并发冲突。</p>
 *
 * <p>全部方法在事务中执行并在结束时回滚，不会污染数据库原始数据。</p>
 */
@SpringBootTest
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
@Transactional(rollbackFor = Exception.class)
class ReservationRuleTest {

    @Autowired
    private ReservationService reservationService;
    @Autowired
    private ReservationMapper reservationMapper;
    @Autowired
    private SeatMapper seatMapper;

    /** 模拟登录用户，避免依赖真实 JWT */
    private void loginAs(Long userId, String username) {
        LoginUser.set(new LoginUser(userId, username, username,
                List.of("user"), List.of(PermissionCodes.RESERVATION_CREATE)));
    }

    /** 取一个可用座位 */
    private Seat pickAvailableSeat() {
        List<Seat> seats = seatMapper.selectList(null);
        for (Seat seat : seats) {
            if (seat.getStatus() != null && seat.getStatus() == 1) {
                return seat;
            }
        }
        throw new IllegalStateException("没有可用座位");
    }

    private ReservationCreateRequest buildRequest(Seat seat) {
        ReservationCreateRequest request = new ReservationCreateRequest();
        request.setSeatId(seat.getSeatId());
        request.setReserveDate(LocalDate.now().plusDays(1));
        request.setPeriod("morning");
        return request;
    }

    /**
     * 正常流程：第一个预约应当成功。
     */
    @Test
    @Order(1)
    void testFirstReservationSucceeds() {
        loginAs(9001L, "rule_user");
        Seat seat = pickAvailableSeat();
        Assertions.assertNotNull(reservationService.createReservation(buildRequest(seat)));
    }

    /**
     * 核心规则：同一用户已有生效预约时，再预约其他座位必须被拒绝。
     *
     * <p>换座位必须先取消当前预约，不做自动切换。</p>
     */
    @Test
    @Order(2)
    void testSecondReservationRejectedForSameUser() {
        loginAs(9002L, "rule_user2");
        Seat first = pickAvailableSeat();
        reservationService.createReservation(buildRequest(first));

        // 再约第二个座位 —— 换成别的座位、别的时段都不行（同时只能有一个）
        Seat second = seatMapper.selectList(null).stream()
                .filter(s -> !s.getSeatId().equals(first.getSeatId()))
                .filter(s -> s.getStatus() != null && s.getStatus() == 1)
                .findFirst()
                .orElseThrow();

        ReservationCreateRequest secondReq = buildRequest(second);
        secondReq.setPeriod("afternoon");

        RuntimeException ex = Assertions.assertThrows(RuntimeException.class,
                () -> reservationService.createReservation(secondReq));
        Assertions.assertTrue(ex.getMessage().contains("请先在我的预约中取消当前座位的预约"),
                "错误提示应说明需先取消当前预约，实际为：" + ex.getMessage());
    }

    /**
     * 同一用户同一时段、换座位预约也必须被拒绝（用户维度约束与座位维度无关）。
     */
    @Test
    @Order(6)
    void testSameUserCannotBookDifferentSeatSameSlot() {
        loginAs(9007L, "rule_user7");
        Seat first = pickAvailableSeat();
        reservationService.createReservation(buildRequest(first));

        Seat second = seatMapper.selectList(null).stream()
                .filter(s -> !s.getSeatId().equals(first.getSeatId()))
                .filter(s -> s.getStatus() != null && s.getStatus() == 1)
                .findFirst()
                .orElseThrow();

        RuntimeException ex = Assertions.assertThrows(RuntimeException.class,
                () -> reservationService.createReservation(buildRequest(second)));
        Assertions.assertTrue(ex.getMessage().contains("请先在我的预约中取消当前座位的预约"),
                "错误提示应说明需先取消当前预约，实际为：" + ex.getMessage());
    }

    @Test
    @Order(7)
    void testPastDateRejected() {
        loginAs(9008L, "rule_user8");
        Seat seat = pickAvailableSeat();
        ReservationCreateRequest request = new ReservationCreateRequest();
        request.setSeatId(seat.getSeatId());
        request.setReserveDate(LocalDate.now().minusDays(1));
        RuntimeException ex = Assertions.assertThrows(RuntimeException.class,
                () -> reservationService.createReservation(request));
        Assertions.assertTrue(ex.getMessage().contains("不能预约过去的日期"));
    }

    /**
     * 不同用户互不影响：用户 B 不受用户 A 的预约影响。
     */
    @Test
    @Order(3)
    void testDifferentUsersCanReserveIndependently() {
        loginAs(9003L, "rule_user3");
        Seat seat = pickAvailableSeat();
        Assertions.assertNotNull(reservationService.createReservation(buildRequest(seat)));

        // 换另一个用户约另一个座位，应成功
        Seat other = seatMapper.selectList(null).stream()
                .filter(s -> !s.getSeatId().equals(seat.getSeatId()))
                .filter(s -> s.getStatus() != null && s.getStatus() == 1)
                .findFirst()
                .orElseThrow();
        loginAs(9004L, "rule_user4");
        Assertions.assertNotNull(reservationService.createReservation(buildRequest(other)));
    }

    /**
     * 取消后释放名额：取消掉生效预约后应能重新预约。
     */
    @Test
    @Order(4)
    void testCancelReleasesQuota() {
        loginAs(9005L, "rule_user5");
        Seat seat = pickAvailableSeat();
        Long id = reservationService.createReservation(buildRequest(seat)).getReservationId();

        reservationService.cancelReservation(id);

        // 名额已释放，可以再约
        Assertions.assertNotNull(reservationService.createReservation(buildRequest(seat)));
    }

    /**
     * my-active 只返回当前真正生效的预约，取消后应为 null。
     */
    @Test
    @Order(5)
    void testGetMyActiveReservation() {
        loginAs(9006L, "rule_user6");
        Seat seat = pickAvailableSeat();
        Long id = reservationService.createReservation(buildRequest(seat)).getReservationId();

        Assertions.assertNotNull(reservationService.getMyActiveReservation());

        reservationService.cancelReservation(id);
        Assertions.assertNull(reservationService.getMyActiveReservation());
    }
}
