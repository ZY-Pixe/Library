package com.lib.vo;

import lombok.Data;

import java.time.LocalDateTime;
import java.time.LocalTime;

/**
 * 座位明细视图对象（含所属楼栋、楼层、区域名称）。
 */
@Data
public class SeatVO {

    /** 座位ID */
    private Long seatId;

    /** 所属区域ID */
    private Integer areaId;

    /** 区域名称 */
    private String areaName;

    /** 区域编码 */
    private String areaCode;

    /** 所属楼层ID */
    private Integer floorId;

    /** 楼层名称 */
    private String floorName;

    /** 所属楼栋ID */
    private Long buildingId;

    /** 楼栋名称 */
    private String buildingName;

    /** 列字母 */
    private String colLetter;

    /** 行号 */
    private Integer rowNum;

    /** 座位编号 */
    private String seatNo;

    /** 座位编码 */
    private String seatCode;

    /** 状态：1=可用，0=不可用，2=已预约 */
    private Integer status;

    /** 开放时间（继承自所属楼栋） */
    private LocalTime openTime;

    /** 关闭时间（继承自所属楼栋） */
    private LocalTime closeTime;

    /** 有效状态：1=开放 0=关闭（楼栋、楼层或区域停用时本座位跟着关闭） */
    private Integer effectiveStatus;

    /** 关闭原因（上一级关闭时说明是哪一级关闭） */
    private String closedReason;

    /** 所属楼栋状态（联表带出，用于计算有效状态） */
    private Integer buildingStatus;

    /** 所属楼层状态（联表带出，用于计算有效状态） */
    private Integer floorStatus;

    /** 所属区域状态（联表带出，用于计算有效状态） */
    private Integer areaStatus;

    /** 备注 */
    private String remark;

    /** 更新时间 */
    private LocalDateTime updatedAt;
}
