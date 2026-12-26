package com.lib.dto;

import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 楼层查询条件。
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class FloorQuery extends PageQuery {

    /** 所属楼栋ID */
    private Integer buildingId;
}
