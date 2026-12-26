package com.lib.controller;

import com.lib.common.PermissionCodes;
import com.lib.common.Result;
import com.lib.dto.SeatQuery;
import com.lib.entity.Seat;
import com.lib.service.SeatService;
import com.lib.vo.SeatVO;
import com.lib.config.RequirePermission;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 座位接口。
 */
@RestController
@RequestMapping("/api/seats")
@RequiredArgsConstructor
public class SeatController {

    private final SeatService seatService;

    /**
     * 分页查询座位。
     */
    @RequirePermission(PermissionCodes.SEAT_LIST)
    @GetMapping
    public Result<?> page(SeatQuery query) {
        return Result.success(seatService.pageSeat(query));
    }

    /**
     * 联表查询座位明细（含楼栋、楼层、区域名称）。
     */
    @RequirePermission(PermissionCodes.SEAT_LIST)
    @GetMapping("/detail")
    public Result<List<SeatVO>> detail(SeatQuery query) {
        return Result.success(seatService.listSeatDetail(query));
    }

    /**
     * 根据ID查询座位。
     */
    @RequirePermission(PermissionCodes.SEAT_LIST)
    @GetMapping("/{seatId}")
    public Result<Seat> get(@PathVariable Long seatId) {
        return Result.success(seatService.getByIdOrThrow(seatId));
    }

    /**
     * 新增座位。
     */
    @RequirePermission(PermissionCodes.SEAT_ADD)
    @PostMapping
    public Result<Void> create(@RequestBody Seat seat) {
        seatService.createSeat(seat);
        return Result.success("新增座位成功", null);
    }

    /**
     * 批量新增座位。
     */
    @RequirePermission(PermissionCodes.SEAT_ADD)
    @PostMapping("/batch")
    public Result<Void> createBatch(@RequestBody List<Seat> seats) {
        seatService.createSeats(seats);
        return Result.success("批量新增座位成功", null);
    }

    /**
     * 更新座位。
     */
    @RequirePermission(PermissionCodes.SEAT_EDIT)
    @PutMapping("/{seatId}")
    public Result<Void> update(@PathVariable Long seatId, @RequestBody Seat seat) {
        seat.setSeatId(seatId);
        seatService.updateSeat(seat);
        return Result.success("更新座位成功", null);
    }

    /**
     * 删除座位。
     */
    @RequirePermission(PermissionCodes.SEAT_DELETE)
    @DeleteMapping("/{seatId}")
    public Result<Void> delete(@PathVariable Long seatId) {
        seatService.deleteSeat(seatId);
        return Result.success("删除座位成功", null);
    }
}
