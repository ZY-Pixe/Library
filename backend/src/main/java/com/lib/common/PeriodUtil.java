package com.lib.common;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * 预约时段工具。
 *
 * 新预约使用 allday，旧记录保留以下时段编码。
 * <ul>
 *     <li>morning —— 上午 08:00-12:00</li>
 *     <li>afternoon —— 下午 12:00-18:00</li>
 *     <li>evening —— 晚上 18:00-22:00</li>
 * </ul>
 */
public final class PeriodUtil {

    public static final String ALL_DAY = "allday";

    /** 上午 */
    public static final String MORNING = "morning";
    /** 下午 */
    public static final String AFTERNOON = "afternoon";
    /** 晚上 */
    public static final String EVENING = "evening";

    private PeriodUtil() {
    }

    /**
     * 判断时段编码是否合法。
     */
    public static boolean isValid(String period) {
        return ALL_DAY.equals(period) || MORNING.equals(period)
                || AFTERNOON.equals(period)
                || EVENING.equals(period);
    }

    /**
     * 取时段中文名，非法值原样返回。
     */
    public static String name(String period) {
        return switch (period == null ? "" : period) {
            case ALL_DAY -> "全天";
            case MORNING -> "上午";
            case AFTERNOON -> "下午";
            case EVENING -> "晚上";
            default -> period;
        };
    }

    /**
     * 取时段对应的时间段描述，如「08:00-12:00」。
     */
    public static String range(String period) {
        return switch (period == null ? "" : period) {
            case MORNING -> "08:00-12:00";
            case AFTERNOON -> "12:00-18:00";
            case EVENING -> "18:00-22:00";
            default -> "";
        };
    }

    /**
     * 取时段起始时刻。
     */
    public static LocalTime startTime(String period) {
        return switch (period == null ? "" : period) {
            case MORNING -> LocalTime.of(8, 0);
            case AFTERNOON -> LocalTime.of(12, 0);
            case EVENING -> LocalTime.of(18, 0);
            default -> null;
        };
    }

    /**
     * 取时段的结束时刻，用于判断该时段是否已经过去。
     */
    public static LocalTime endTime(String period) {
        return switch (period == null ? "" : period) {
            case MORNING -> LocalTime.of(12, 0);
            case AFTERNOON -> LocalTime.of(18, 0);
            case EVENING -> LocalTime.of(22, 0);
            default -> null;
        };
    }

    /**
     * 判断时段与开放时间是否有交集。
     *
     * <p>楼栋的开放 / 关闭时间是唯一的权威来源，楼层、区域、座位全部继承它，
     * 预约时段按楼栋的开放窗口裁剪。</p>
     *
     * @param period   时段编码
     * @param openTime  楼栋开放时间，null 表示不限制
     * @param closeTime 楼栋关闭时间，null 表示不限制
     * @return true 表示该时段有可预约的时间
     */
    public static boolean covers(String period, LocalTime openTime, LocalTime closeTime) {
        return window(period,openTime,closeTime) != null;
    }

    public record Window(String value, String label, LocalTime start, LocalTime end) {}

    /** 按楼栋开放时间裁剪上午、下午和晚上。 */
    public static Window window(String period, LocalTime open, LocalTime close) {
        if (ALL_DAY.equals(period)) {
            if (open == null) open = LocalTime.of(8, 0);
            if (close == null) close = LocalTime.of(22, 0);
            if (!open.isBefore(close)) return null;
            DateTimeFormatter format = DateTimeFormatter.ofPattern("HH:mm");
            return new Window(ALL_DAY, "全天 " + open.format(format) + "-" + close.format(format), open, close);
        }
        LocalTime from=switch(period == null ? "" : period) {
            case MORNING -> LocalTime.MIN;
            case AFTERNOON -> LocalTime.NOON;
            case EVENING -> LocalTime.of(18,0);
            default -> null;
        };
        LocalTime to=switch(period == null ? "" : period) {
            case MORNING -> LocalTime.NOON;
            case AFTERNOON -> LocalTime.of(18,0);
            case EVENING -> LocalTime.MAX;
            default -> null;
        };
        if(from==null) return null;
        if(open==null) open=LocalTime.of(8,0);
        if(close==null) close=LocalTime.of(22,0);
        LocalTime start=from.isAfter(open)?from:open, end=to.isBefore(close)?to:close;
        if(!start.isBefore(end)) return null;
        DateTimeFormatter format=DateTimeFormatter.ofPattern("HH:mm");
        return new Window(period,name(period)+" "+start.format(format)+"-"+end.format(format),start,end);
    }

    public static List<Window> windows(LocalTime open,LocalTime close) {
        List<Window> result=new ArrayList<>();
        for(String p:List.of(MORNING,AFTERNOON,EVENING)) {
            Window w=window(p,open,close);
            if(w!=null) result.add(w);
        }
        return result;
    }

    public static boolean isPast(LocalDate date,String period,LocalTime open,LocalTime close) {
        Window w=window(period,open,close);
        return w==null || date.isBefore(LocalDate.now()) ||
            (date.equals(LocalDate.now()) && !LocalTime.now().isBefore(w.end()));
    }

    /**
     * 判断某个「日期 + 时段」是否已经结束（已过去的时间不再占用座位名额）。
     *
     * @param date   预约日期
     * @param period 时段编码
     * @return 今天的时段过了结束时间，或日期早于今天，则为 true
     */
    public static boolean isPast(LocalDate date, String period) {
        if (date == null) {
            return false;
        }
        LocalDate today = LocalDate.now();
        if (date.isBefore(today)) {
            return true;
        }
        if (!date.isEqual(today)) {
            return false;
        }
        LocalTime end = endTime(period);
        return end != null && !LocalTime.now().isBefore(end);
    }
}
