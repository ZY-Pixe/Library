package com.lib.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.lib.entity.UserOperationLog;
import com.lib.mapper.UserOperationLogMapper;
import com.lib.service.UserOperationLogService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 用户操作日志服务实现。
 *
 * <p>写入使用 {@code REQUIRES_NEW} 独立事务：用户在 Controller / Service 中的
 * 增删改即使抛异常回滚，失败记录也必须保留下来。</p>
 */
@Service
public class UserOperationLogServiceImpl
        extends ServiceImpl<UserOperationLogMapper, UserOperationLog>
        implements UserOperationLogService {

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW, rollbackFor = Exception.class)
    public void record(String operation) {
        UserOperationLog log = new UserOperationLog();
        log.setOperateTime(LocalDateTime.now());
        log.setOperation(operation);
        baseMapper.insert(log);
    }

    @Override
    public List<UserOperationLog> listRecent(int limit) {
        return list(new LambdaQueryWrapper<UserOperationLog>()
                .orderByDesc(UserOperationLog::getId)
                .last("limit " + Math.max(1, limit)));
    }

    @Override
    public IPage<UserOperationLog> pageLogs(Long pageNum, Long pageSize) {
        long current = pageNum == null || pageNum < 1 ? 1 : pageNum;
        long size = pageSize == null || pageSize < 1 ? 10 : Math.min(pageSize, 200);
        return page(new Page<>(current, size), new LambdaQueryWrapper<UserOperationLog>()
                .orderByDesc(UserOperationLog::getOperateTime)
                .orderByDesc(UserOperationLog::getId));
    }
}
