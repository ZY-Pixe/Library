package com.lib.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.spring.service.IService;
import com.lib.dto.ReservationCreateRequest;
import com.lib.dto.ReservationQuery;
import com.lib.entity.Reservation;
import com.lib.vo.ReservationVO;
import com.lib.vo.SeatMapVO;

import java.time.LocalDate;
import java.util.List;

/**
 * 座位预约服务。
 */
public interface ReservationService extends IService<Reservation> {

    /**
     * 创建预约。
     *
     * <p>会校验座位是否存在、是否可预约、日期是否合法，
     * 该座位在同日期同时段是否已被占用，
     * 以及当前用户是否已持有有效预约（一个用户同时只能预约一个座位）。</p>
     */
    ReservationVO createReservation(ReservationCreateRequest request);

    /**
     * 取消预约。只有预约本人可以取消。
     */
    void cancelReservation(Long reservationId);

    /**
     * 分页查询我的预约记录。
     *
     * @param query  查询条件
     * @param mine   true=只看我的，false=看全部（管理员）
     */
    IPage<ReservationVO> pageMyReservations(ReservationQuery query, boolean mine);

    /** 当前和历史预约按履约情况统一分页。 */
    IPage<ReservationVO> pageRecords(ReservationQuery query, boolean mine);

    /**
     * 查询历史预约记录（已取消、已完成，或过去的日期）。
     */
    IPage<ReservationVO> pageHistory(ReservationQuery query, boolean mine);

    /**
     * 查询区域座位图，标记指定日期时段已被占用的座位。
     */
    SeatMapVO getSeatMap(Integer areaId, LocalDate date, String period);

    /**
     * 查询某日期时段已被占用的座位ID列表（轻量版，供列表页标记）。
     */
    List<Long> listOccupiedSeatIds(LocalDate date, String period);

    /**
     * 查询当前用户当前生效的预约（没有则返回 null）。
     *
     * <p>用于前端在预约前就提示「您已预约了座位」，
     * 避免用户填完表单提交后才被后端拒绝。</p>
     */
    ReservationVO getMyActiveReservation();
}
