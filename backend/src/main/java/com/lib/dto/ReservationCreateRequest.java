package com.lib.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.time.LocalDate;

/**
 * 预约请求。
 */
@Data
public class ReservationCreateRequest {

    /** 座位ID */
    @NotNull(message = "请选择座位")
    private Long seatId;

    /** 预约日期 */
    @NotNull(message = "请选择预约日期")
    private LocalDate reserveDate;

    /** 兼容旧客户端，预约时间由楼栋开放时间决定。 */
    private String period;

    /** 备注 */
    private String remark;
}
