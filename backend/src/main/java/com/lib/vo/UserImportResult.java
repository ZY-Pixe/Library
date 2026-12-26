package com.lib.vo;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * Excel 导入结果。
 */
@Data
public class UserImportResult {

    /** 成功导入条数 */
    private int successCount;

    /** 失败条数 */
    private int failCount;

    /** 失败明细：每条说明原因 */
    private List<String> failMessages = new ArrayList<>();
}
