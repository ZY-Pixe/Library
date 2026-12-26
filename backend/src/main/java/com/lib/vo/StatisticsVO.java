package com.lib.vo;

import lombok.Data;

import java.util.List;

/**
 * 首页统计概览视图对象。
 */
@Data
public class StatisticsVO {

    /** 楼栋总数 */
    private Long buildingCount;

    /** 楼层总数 */
    private Long floorCount;

    /** 区域总数 */
    private Long areaCount;

    /** 座位总数 */
    private Long seatCount;

    /** 可用座位数 */
    private Long availableCount;

    /** 维修中座位数 */
    private Long repairingCount;

    /** 停用座位数 */
    private Long disabledCount;

    /** 座位使用率（百分比，保留两位小数） */
    private Double usageRate;

    /** 各楼栋的座位分布 */
    private List<BuildingStat> buildingStats;

    /**
     * 单个楼栋的座位分布。
     */
    @Data
    public static class BuildingStat {

        /** 楼栋ID */
        private Long buildingId;

        /** 楼栋名称 */
        private String buildingName;

        /** 该楼栋下的座位数 */
        private Long seatCount;

        /** 该楼栋下的可用座位数 */
        private Long availableCount;
    }
}
