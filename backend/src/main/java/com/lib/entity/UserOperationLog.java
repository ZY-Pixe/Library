package com.lib.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 用户操作日志，对应表 user_operation_log。
 *
 * <p>只有三个字段：id、操作时间、具体操作。
 * 用户的新增 / 修改 / 删除无论成功失败都会记录，只增不改。</p>
 */
@Data
@TableName("user_operation_log")
public class UserOperationLog implements Serializable {

    /** 日志ID */
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /** 操作时间 */
    private LocalDateTime operateTime;

    /** 具体操作：操作人 + 动作 + 对象 + 结果（失败时含原因） */
    private String operation;
}
