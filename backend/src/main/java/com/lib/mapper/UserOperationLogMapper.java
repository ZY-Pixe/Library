package com.lib.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.lib.entity.UserOperationLog;
import org.apache.ibatis.annotations.Mapper;

/**
 * 用户操作日志 Mapper。
 */
@Mapper
public interface UserOperationLogMapper extends BaseMapper<UserOperationLog> {
}
