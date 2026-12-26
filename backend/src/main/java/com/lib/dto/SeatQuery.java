package com.lib.dto;

import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 座位查询条件。
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class SeatQuery extends PageQuery {

    /** 所属区域ID */
    private Integer areaId;

    /** 列字母 */
    private String colLetter;

    /** 行号 */
    private Integer rowNum;

    /** 座位编号 */
    private String seatNo;
}
