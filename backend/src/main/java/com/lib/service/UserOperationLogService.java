package com.lib.service;

import java.util.List;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.lib.entity.UserOperationLog;

/**
 * 用户操作日志服务。
 *
 * <p>{@link #record(String)} 必须使用独立事务：用户增删改失败时业务事务会回滚，
 * 但「失败的操作」同样需要留痕，不能被一起回滚掉。</p>
 */
public interface UserOperationLogService {

    /**
     * 记录一条用户操作日志（独立事务，写入即提交）。
     *
     * @param operation 具体操作描述
     */
    void record(String operation);

    /**
     * 查询最近的日志，便于核对。
     */
    List<UserOperationLog> listRecent(int limit);

    /**
     * 分页查询日志（只读，按时间倒序）。
     *
     * <p>日志只增不改不删，本方法是对外查看的唯一入口，不提供删除 / 修改接口。</p>
     */
    IPage<UserOperationLog> pageLogs(Long pageNum, Long pageSize);
}
