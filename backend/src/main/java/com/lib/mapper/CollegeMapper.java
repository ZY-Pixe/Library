package com.lib.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.lib.entity.College;
import org.apache.ibatis.annotations.Mapper;

/** 学院字典 Mapper。 */
@Mapper
public interface CollegeMapper extends BaseMapper<College> {
}
