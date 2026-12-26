package com.lib.vo;

import lombok.Data;

import java.time.LocalTime;
import java.util.List;

/**
 * 楼栋树节点：楼栋 → 楼层 → 区域 → 座位。
 */
@Data
public class BuildingTreeVO {

    /** 楼栋ID */
    private Long buildingId;

    /** 楼栋编码 */
    private String buildingCode;

    /** 楼栋名称 */
    private String buildingName;

    /** 地址 */
    private String address;

    /** 状态 */
    private Integer status;

    /** 开放时间（唯一来源，楼层 / 区域 / 座位均继承它） */
    private LocalTime openTime;

    /** 关闭时间（唯一来源，楼层 / 区域 / 座位均继承它） */
    private LocalTime closeTime;

    /** 楼栋下的楼层列表 */
    private List<FloorTreeVO> floors;

    /**
     * 楼层树节点。
     */
    @Data
    public static class FloorTreeVO {

        /** 楼层ID */
        private Integer floorId;

        /** 楼层编码 */
        private String floorCode;

        /** 楼层名称 */
        private String floorName;

        /** 状态 */
        private Integer status;

        /** 开放时间（继承自楼栋） */
        private LocalTime openTime;

        /** 关闭时间（继承自楼栋） */
        private LocalTime closeTime;

        /** 有效状态：1=开放 0=关闭（楼栋停用时本楼层跟着关闭） */
        private Integer effectiveStatus;

        /** 关闭原因 */
        private String closedReason;

        /** 楼层下的区域列表 */
        private List<AreaTreeVO> areas;
    }

    /**
     * 区域树节点。
     */
    @Data
    public static class AreaTreeVO {

        /** 区域ID */
        private Integer areaId;

        /** 区域编码 */
        private String areaCode;

        /** 区域名称 */
        private String areaName;

        /** 区域类型 */
        private Integer areaType;

        /** 状态 */
        private Integer status;

        /** 开放时间（继承自楼栋） */
        private LocalTime openTime;

        /** 关闭时间（继承自楼栋） */
        private LocalTime closeTime;

        /** 有效状态：1=开放 0=关闭（楼栋或楼层停用时本区域跟着关闭） */
        private Integer effectiveStatus;

        /** 关闭原因 */
        private String closedReason;

        /** 区域下的座位列表 */
        private List<SeatVO> seats;
    }
}
