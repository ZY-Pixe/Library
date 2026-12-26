package com.lib;

import com.lib.common.PeriodUtil;
import org.junit.jupiter.api.Test;
import java.time.LocalTime;
import static org.junit.jupiter.api.Assertions.*;

class PeriodWindowTest {
    @Test void clipsPeriodsToBuildingHours() {
        var windows=PeriodUtil.windows(LocalTime.of(9,30),LocalTime.of(17,15));
        assertEquals(2,windows.size());
        assertEquals("上午 09:30-12:00",windows.get(0).label());
        assertEquals("下午 12:00-17:15",windows.get(1).label());
        assertNull(PeriodUtil.window("evening",LocalTime.of(9,30),LocalTime.of(17,15)));
    }
    @Test void supportsOpeningWithinAfternoonOrEvening() {
        assertEquals("下午 14:00-18:00",PeriodUtil.window("afternoon",LocalTime.of(14,0),LocalTime.of(21,0)).label());
        assertEquals("晚上 18:00-21:00",PeriodUtil.window("evening",LocalTime.of(14,0),LocalTime.of(21,0)).label());
        assertNull(PeriodUtil.window("morning",LocalTime.of(14,0),LocalTime.of(21,0)));
    }
}
