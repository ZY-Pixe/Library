package com.lib.controller;

import com.lib.common.LoginUser;
import com.lib.common.PermissionCodes;
import com.lib.common.Result;
import com.lib.config.RequireLogin;
import com.lib.config.RequirePermission;
import com.lib.dto.ReservationCreateRequest;
import com.lib.dto.ReservationQuery;
import com.lib.service.ReservationService;
import com.lib.vo.ReservationVO;
import com.lib.vo.SeatMapVO;
import lombok.RequiredArgsConstructor;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

/**
 * 座位预约接口。
 */
@RestController
@RequestMapping("/api/reservations")
@RequiredArgsConstructor
@RequireLogin
public class ReservationController {

    private final ReservationService reservationService;

    /**
     * 创建预约。
     */
    @RequirePermission(PermissionCodes.RESERVATION_CREATE)
    @PostMapping
    public Result<ReservationVO> create(@Valid @RequestBody ReservationCreateRequest request) {
        return Result.success("预约成功", reservationService.createReservation(request));
    }

    /**
     * 取消预约。
     */
    @RequirePermission(PermissionCodes.RESERVATION_CANCEL)
    @PostMapping("/{reservationId}/cancel")
    public Result<Void> cancel(@PathVariable Long reservationId) {
        reservationService.cancelReservation(reservationId);
        return Result.success("已取消预约", null);
    }

    /**
     * 我的预约（当前有效的预约）。
     *
     * @param scope all=查看全部（管理员），mine=只看自己的
     */
    @RequirePermission(PermissionCodes.RESERVATION_LIST)
    @GetMapping
    public Result<?> page(ReservationQuery query,
                          @RequestParam(defaultValue = "mine") String scope) {
        boolean mine = !"all".equals(scope) || !canViewAllReservations();
        return Result.success(reservationService.pageMyReservations(query, mine));
    }

    @RequirePermission(PermissionCodes.RESERVATION_LIST)
    @GetMapping("/records")
    public Result<?> records(ReservationQuery query,
                             @RequestParam(defaultValue = "mine") String scope) {
        boolean mine = !"all".equals(scope) || !canViewAllReservations();
        return Result.success(reservationService.pageRecords(query, mine));
    }

    /**
     * 预约历史记录（已取消、已完成、过去的日期）。
     */
    @RequirePermission(PermissionCodes.RESERVATION_LIST)
    @GetMapping("/history")
    public Result<?> history(ReservationQuery query,
                             @RequestParam(defaultValue = "mine") String scope) {
        boolean mine = !"all".equals(scope) || !canViewAllReservations();
        return Result.success(reservationService.pageHistory(query, mine));
    }

    /**
     * 查询区域座位图，标记指定日期时段已被占用的座位。
     */
    @RequirePermission(PermissionCodes.SEATMAP_VIEW)
    @GetMapping("/seat-map")
    public Result<SeatMapVO> seatMap(@RequestParam Integer areaId,
                                      @RequestParam LocalDate date,
                                      @RequestParam(required = false) String period) {
        return Result.success(reservationService.getSeatMap(areaId, date, period));
    }

    /**
     * 查询某日期时段已被占用的座位ID。
     */
    @RequirePermission(PermissionCodes.SEATMAP_VIEW)
    @GetMapping("/occupied-seats")
    public Result<List<Long>> occupiedSeats(@RequestParam LocalDate date,
                                            @RequestParam String period) {
        return Result.success(reservationService.listOccupiedSeatIds(date, period));
    }

    /**
     * 查询当前用户当前生效的预约（没有则 data 为 null）。
     *
     * <p>前端在打开预约弹窗前调用，用于提示「您已预约了座位」，
     * 避免用户提交后才被后端拒绝。</p>
     */
    @RequirePermission(PermissionCodes.RESERVATION_LIST)
    @GetMapping("/my-active")
    public Result<ReservationVO> myActive() {
        return Result.success(reservationService.getMyActiveReservation());
    }

    private boolean canViewAllReservations() {
        LoginUser user = LoginUser.require();
        return user.hasPermission(PermissionCodes.RESERVATION_LIST_ALL);
    }
}
