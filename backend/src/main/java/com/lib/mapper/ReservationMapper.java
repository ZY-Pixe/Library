package com.lib.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.lib.entity.Reservation;
import org.apache.ibatis.annotations.Mapper;

/**
 * 座位预约 Mapper。
 */
@Mapper
public interface ReservationMapper extends BaseMapper<Reservation> {
}
