package com.lib.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.spring.service.IService;
import com.lib.dto.SeatQuery;
import com.lib.entity.Seat;
import com.lib.vo.SeatVO;

import java.util.List;

/**
 * 座位服务。
 */
public interface SeatService extends IService<Seat> {

    /**
     * 分页查询座位。
     */
    IPage<Seat> pageSeat(SeatQuery query);

    /**
     * 根据ID查询座位，不存在则抛业务异常。
     */
    Seat getByIdOrThrow(Long seatId);

    /**
     * 新增座位。
     */
    void createSeat(Seat seat);

    /**
     * 更新座位。
     */
    void updateSeat(Seat seat);

    /**
     * 删除座位。
     */
    void deleteSeat(Long seatId);

    /**
     * 联表查询座位明细（含楼栋、楼层、区域名称）。
     */
    List<SeatVO> listSeatDetail(SeatQuery query);

    /**
     * 批量新增座位。
     */
    void createSeats(List<Seat> seats);
}
