package com.lib.service;

import com.lib.vo.DictionaryVO;

import java.util.List;

/**
 * 学院 / 专业 / 班级 字典服务（只读）。
 */
public interface DictionaryService {

    /** 学院 -> 专业 -> 班级 完整级联树。 */
    List<DictionaryVO> tree();

    /** 全部启用中的学院名称（按 sort）。 */
    List<String> listCollegeNames();

    /** 指定学院下启用中的专业名称（按 sort）。 */
    List<String> listMajorNames(String collegeName);

    /** 指定学院 + 专业下启用中的班级名称（按 sort）。 */
    List<String> listClassNames(String collegeName, String majorName);

    /** 校验学院存在且启用。 */
    boolean collegeExists(String collegeName);

    /** 校验专业属于指定学院且启用。 */
    boolean majorBelongsTo(String collegeName, String majorName);

    /** 校验班级属于指定学院 + 专业且启用。 */
    boolean classBelongsTo(String collegeName, String majorName, String className);
}
