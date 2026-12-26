package com.lib.common;

import lombok.Data;

import java.io.Serializable;
import java.time.LocalTime;

/**
 * 空间链路的开放状态。
 *
 * <p>楼栋是开放 / 关闭时间的唯一来源，楼层、区域、座位全部继承它，
 * 因此这里的 openTime / closeTime 取自所属楼栋。</p>
 *
 * <p>关闭状态自上而下级联：楼栋停用 → 其下所有楼层、区域、座位都算关闭；
 * 楼层停用 → 其下区域、座位关闭；区域停用 → 其下座位关闭。</p>
 */
@Data
public class SpaceOpenState implements Serializable {

    /** 所属楼栋ID */
    private Long buildingId;

    /** 所属楼栋名称 */
    private String buildingName;

    /** 开放时间（继承自楼栋） */
    private LocalTime openTime;

    /** 关闭时间（继承自楼栋） */
    private LocalTime closeTime;

    /** 整条链路是否处于关闭状态 */
    private Boolean closed = Boolean.FALSE;

    /** 关闭原因，说明是哪一级关闭的 */
    private String closedReason;

    /**
     * 判断时段与楼栋开放时间是否有交集。
     */
    public boolean coversPeriod(String period) {
        return PeriodUtil.covers(period, openTime, closeTime);
    }

    /**
     * 生成时段不可用的提示文案。
     */
    public String periodUnavailableReason(String period) {
        String building = buildingName == null ? "所属楼栋" : buildingName;
        return "「" + building + "」的开放时间为 "
                + (openTime == null ? "不限" : openTime)
                + " - " + (closeTime == null ? "不限" : closeTime)
                + "，" + PeriodUtil.name(period) + "时段不在开放时间内";
    }
}
