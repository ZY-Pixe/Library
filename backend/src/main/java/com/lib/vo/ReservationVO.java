package com.lib.vo;

import lombok.Data;

import java.io.Serializable;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 预约记录视图对象（联表展示座位与区域信息）。
 */
@Data
public class ReservationVO implements Serializable {

    /** 预约ID */
    private Long reservationId;

    /** 座位ID */
    private Long seatId;

    /** 座位编号 */
    private String seatNo;

    /** 座位编码 */
    private String seatCode;

    /** 所属区域ID */
    private Integer areaId;

    /** 区域名称 */
    private String areaName;

    /** 所属楼层ID */
    private Integer floorId;

    /** 楼层名称 */
    private String floorName;

    /** 所属楼栋ID */
    private Long buildingId;

    /** 楼栋名称 */
    private String buildingName;

    /** 预约人ID */
    private Long userId;

    /** 预约人用户名 */
    private String username;

    /** 预约人昵称 */
    private String nickname;

    /** 预约日期 */
    private LocalDate reserveDate;

    /** 时段 */
    private String period;

    /** 时段中文名 */
    private String periodName;

    /** 状态：1=有效 2=已取消 3=已完成 */
    private Integer status;

    /** 状态中文名 */
    private String statusName;

    private LocalDateTime checkedInAt;

    /** 暂离截止时间，已返回时为空 */
    private LocalDateTime leftUntil;

    /** 备注 */
    private String remark;

    /** 取消时间 */
    private LocalDateTime cancelledAt;

    /** 创建时间 */
    private LocalDateTime createdAt;
}
