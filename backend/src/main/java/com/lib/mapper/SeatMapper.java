package com.lib.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.lib.entity.Seat;
import com.lib.vo.SeatVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface SeatMapper extends BaseMapper<Seat> {

    /**
     * 联表查询座位明细（含楼栋、楼层、区域名称）。
     *
     * @param areaId   区域ID，可为 null
     * @param keyword  关键字，可为 null
     * @param status   状态，可为 null
     * @return 座位明细列表
     */
    List<SeatVO> selectSeatDetailList(@Param("areaId") Integer areaId,
                                       @Param("keyword") String keyword,
                                       @Param("status") Integer status);
}
