package com.lib.service;

import com.lib.vo.StatisticsVO;

/**
 * 统计服务。
 */
public interface StatisticsService {

    /**
     * 查询首页统计概览。
     *
     * <p>所有统计均基于未逻辑删除的数据。</p>
     */
    StatisticsVO overview();
}
