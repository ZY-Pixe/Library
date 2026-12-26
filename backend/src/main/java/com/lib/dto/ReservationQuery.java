package com.lib.dto;

import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDate;

/**
 * 预约查询条件。
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class ReservationQuery extends PageQuery {

    /** 座位ID */
    private Long seatId;

    private Long userId;

    /** 预约日期 */
    private LocalDate reserveDate;

    /** 时段：morning/afternoon/evening */
    private String period;

    public enum Category { ALL, PENDING, FULFILLED, CANCELLED, VIOLATION }

    private Category category = Category.ALL;

    /** 座位所属区域ID */
    private Integer areaId;

    /** 楼栋ID */
    private Integer buildingId;

    /** 楼层ID */
    private Integer floorId;
}
