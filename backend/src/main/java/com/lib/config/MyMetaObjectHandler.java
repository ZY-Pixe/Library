package com.lib.config;

import com.baomidou.mybatisplus.core.handlers.MetaObjectHandler;
import org.apache.ibatis.reflection.MetaObject;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

/**
 * 公共字段自动填充：创建时间、更新时间、逻辑删除标记。
 */
@Component
public class MyMetaObjectHandler implements MetaObjectHandler {

    /** 未删除时的逻辑删除标记值 */
    private static final String NOT_DELETED = "1970-01-01 00:00:00.000";

    @Override
    public void insertFill(MetaObject metaObject) {
        LocalDateTime now = LocalDateTime.now();
        this.strictInsertFill(metaObject, "createdAt", LocalDateTime.class, now);
        this.strictInsertFill(metaObject, "updatedAt", LocalDateTime.class, now);
        this.strictInsertFill(metaObject, "deleted", LocalDateTime.class,
                LocalDateTime.parse(NOT_DELETED.replace(' ', 'T')));
    }

    @Override
    public void updateFill(MetaObject metaObject) {
        // 更新时只刷新 updatedAt，createdAt 保持原值
        this.strictUpdateFill(metaObject, "updatedAt", LocalDateTime.class, LocalDateTime.now());
    }
}
