package com.lib.dto;

import lombok.Data;

/**
 * 分页查询参数基类。
 */
@Data
public class PageQuery {

    /** 页码，从 1 开始 */
    private Long pageNum = 1L;

    /** 每页条数 */
    private Long pageSize = 10L;

    /** 关键字（名称/编码模糊匹配） */
    private String keyword;

    /** 状态筛选 */
    private Integer status;

    public long safePageNum() {
        return pageNum == null || pageNum < 1 ? 1 : pageNum;
    }

    public long safePageSize() {
        return pageSize == null || pageSize < 1 ? 10 : Math.min(pageSize, 200);
    }
}
