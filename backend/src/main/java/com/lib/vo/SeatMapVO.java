package com.lib.vo;

import lombok.Data;

import java.io.Serializable;
import java.time.LocalTime;
import java.util.List;

/**
 * 区域座位图，用于前端网格渲染。
 */
@Data
public class SeatMapVO implements Serializable {

    /** 区域ID */
    private Integer areaId;

    /** 区域名称 */
    private String areaName;

    /** 区域类型：1=自习区 2=阅览区 3=电子阅览区 4=研讨室 */
    private Integer areaType;

    /** 楼层ID */
    private Integer floorId;

    /** 楼层名称 */
    private String floorName;

    /** 楼栋ID */
    private Long buildingId;

    /** 楼栋名称 */
    private String buildingName;

    /** 开放时间（继承自楼栋，楼层/区域/座位一致） */
    private LocalTime openTime;

    /** 关闭时间（继承自楼栋，楼层/区域/座位一致） */
    private LocalTime closeTime;

    /** 该区域当前是否关闭（楼栋或楼层关闭时区域跟着关闭） */
    private Boolean closed = Boolean.FALSE;

    /** 关闭原因 */
    private String closedReason;

    /** 所选时段是否被开放时间覆盖 */
    private Boolean periodCovered = Boolean.TRUE;
    private List<com.lib.common.PeriodUtil.Window> periodOptions = List.of();

    /** 所选时段不可用的原因 */
    private String periodUnavailableReason;

    /** 列字母列表，按顺序排列（如 a、b、c） */
    private List<String> columns;

    /** 行号列表，升序排列 */
    private List<Integer> rows;

    /** 座位明细 */
    private List<SeatCellVO> seats;

    /**
     * 单个座位格子。
     */
    @Data
    public static class SeatCellVO implements Serializable {

        /** 座位ID */
        private Long seatId;

        /** 列字母 */
        private String colLetter;

        /** 行号 */
        private Integer rowNum;

        /** 座位编号 */
        private String seatNo;

        /** 座位编码 */
        private String seatCode;

        /** 座位状态：1=可用 2=维修 3=停用 */
        private Integer status;

        /** 该座位在所选日期时段是否已被预约 */
        private Boolean occupied;

        /** 所选日期已被预约的时段 */
        private List<String> occupiedPeriods = List.of();

        /** 若被预约，是被谁预约的（自己预约时显示"我"） */
        private String occupiedBy;

        /** 该座位当前是否可预约（上级关闭或时段不可用时为 false） */
        private Boolean bookable = Boolean.TRUE;

        /** 不可预约的原因 */
        private String unavailableReason;

        /** 备注 */
        private String remark;
    }
}
