package com.lib.controller;

import com.lib.common.Result;
import com.lib.config.RequireLogin;
import com.lib.service.DictionaryService;
import com.lib.vo.DictionaryVO;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 学院 / 专业 / 班级 字典查询接口（只读）。
 *
 * <p>供用户管理页级联下拉使用，登录即可查，不做写操作。</p>
 */
@RestController
@RequestMapping("/api/dictionaries")
@RequiredArgsConstructor
@RequireLogin
public class DictionaryController {

    private final DictionaryService dictionaryService;

    /** 学院 -> 专业 -> 班级 完整级联树。 */
    @GetMapping("/tree")
    public Result<List<DictionaryVO>> tree() {
        return Result.success(dictionaryService.tree());
    }

    /** 全部学院名称。 */
    @GetMapping("/colleges")
    public Result<List<String>> colleges() {
        return Result.success(dictionaryService.listCollegeNames());
    }

    /** 指定学院下的专业名称。 */
    @GetMapping("/majors")
    public Result<List<String>> majors(@RequestParam String college) {
        return Result.success(dictionaryService.listMajorNames(college));
    }

    /** 指定学院 + 专业下的班级名称。 */
    @GetMapping("/classes")
    public Result<List<String>> classes(@RequestParam String college, @RequestParam String major) {
        return Result.success(dictionaryService.listClassNames(college, major));
    }
}
