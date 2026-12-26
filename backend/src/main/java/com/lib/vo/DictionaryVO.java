package com.lib.vo;

import lombok.Data;

import java.util.List;

/**
 * 级联选择用的字典项：id + 名称 + 子级。
 *
 * <p>学院 / 专业 / 班级共用此结构：
 * 学院项 children = 专业，专业项 children = 班级。</p>
 */
@Data
public class DictionaryVO {

    private Long id;

    private String name;

    private List<DictionaryVO> children;
}
