package com.lib.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.lib.entity.ClassInfo;
import com.lib.entity.College;
import com.lib.entity.Major;
import com.lib.mapper.ClassInfoMapper;
import com.lib.mapper.CollegeMapper;
import com.lib.mapper.MajorMapper;
import com.lib.service.DictionaryService;
import com.lib.vo.DictionaryVO;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

/** 学院 / 专业 / 班级 字典服务实现（只读，查库带逻辑删除过滤）。 */
@Service
public class DictionaryServiceImpl implements DictionaryService {

    private final CollegeMapper collegeMapper;
    private final MajorMapper majorMapper;
    private final ClassInfoMapper classInfoMapper;

    public DictionaryServiceImpl(CollegeMapper collegeMapper,
                                 MajorMapper majorMapper,
                                 ClassInfoMapper classInfoMapper) {
        this.collegeMapper = collegeMapper;
        this.majorMapper = majorMapper;
        this.classInfoMapper = classInfoMapper;
    }

    private List<College> enabledColleges() {
        return collegeMapper.selectList(new LambdaQueryWrapper<College>()
                .eq(College::getStatus, 1)
                .orderByAsc(College::getSort)
                .orderByAsc(College::getCollegeId));
    }

    private List<Major> enabledMajors() {
        return majorMapper.selectList(new LambdaQueryWrapper<Major>()
                .eq(Major::getStatus, 1)
                .orderByAsc(Major::getSort)
                .orderByAsc(Major::getMajorId));
    }

    private List<ClassInfo> enabledClasses() {
        return classInfoMapper.selectList(new LambdaQueryWrapper<ClassInfo>()
                .eq(ClassInfo::getStatus, 1)
                .orderByAsc(ClassInfo::getSort)
                .orderByAsc(ClassInfo::getClassId));
    }

    @Override
    public List<DictionaryVO> tree() {
        List<Major> majors = enabledMajors();
        List<ClassInfo> classes = enabledClasses();
        List<DictionaryVO> result = new ArrayList<>();
        for (College college : enabledColleges()) {
            DictionaryVO collegeVO = new DictionaryVO();
            collegeVO.setId(college.getCollegeId());
            collegeVO.setName(college.getCollegeName());

            List<DictionaryVO> majorVOs = new ArrayList<>();
            for (Major major : majors) {
                if (!major.getCollegeId().equals(college.getCollegeId())) {
                    continue;
                }
                DictionaryVO majorVO = new DictionaryVO();
                majorVO.setId(major.getMajorId());
                majorVO.setName(major.getMajorName());

                List<DictionaryVO> classVOs = new ArrayList<>();
                for (ClassInfo ci : classes) {
                    if (ci.getMajorId().equals(major.getMajorId())) {
                        DictionaryVO classVO = new DictionaryVO();
                        classVO.setId(ci.getClassId());
                        classVO.setName(ci.getClassName());
                        classVOs.add(classVO);
                    }
                }
                majorVO.setChildren(classVOs);
                majorVOs.add(majorVO);
            }
            collegeVO.setChildren(majorVOs);
            result.add(collegeVO);
        }
        return result;
    }

    @Override
    public List<String> listCollegeNames() {
        return enabledColleges().stream().map(College::getCollegeName).toList();
    }

    @Override
    public List<String> listMajorNames(String collegeName) {
        College college = findCollegeByName(collegeName);
        if (college == null) {
            return List.of();
        }
        Long collegeId = college.getCollegeId();
        return enabledMajors().stream()
                .filter(m -> m.getCollegeId().equals(collegeId))
                .map(Major::getMajorName)
                .toList();
    }

    @Override
    public List<String> listClassNames(String collegeName, String majorName) {
        Long majorId = findMajorId(collegeName, majorName);
        if (majorId == null) {
            return List.of();
        }
        return enabledClasses().stream()
                .filter(c -> c.getMajorId().equals(majorId))
                .map(ClassInfo::getClassName)
                .toList();
    }

    @Override
    public boolean collegeExists(String collegeName) {
        return findCollegeByName(collegeName) != null;
    }

    @Override
    public boolean majorBelongsTo(String collegeName, String majorName) {
        return findMajorId(collegeName, majorName) != null;
    }

    @Override
    public boolean classBelongsTo(String collegeName, String majorName, String className) {
        Long majorId = findMajorId(collegeName, majorName);
        if (majorId == null) {
            return false;
        }
        return classInfoMapper.selectCount(new LambdaQueryWrapper<ClassInfo>()
                .eq(ClassInfo::getMajorId, majorId)
                .eq(ClassInfo::getClassName, className)
                .eq(ClassInfo::getStatus, 1)) > 0;
    }

    private College findCollegeByName(String collegeName) {
        if (collegeName == null || collegeName.isBlank()) {
            return null;
        }
        return collegeMapper.selectOne(new LambdaQueryWrapper<College>()
                .eq(College::getCollegeName, collegeName.trim())
                .eq(College::getStatus, 1)
                .last("limit 1"));
    }

    private Long findMajorId(String collegeName, String majorName) {
        College college = findCollegeByName(collegeName);
        if (college == null || majorName == null || majorName.isBlank()) {
            return null;
        }
        Major major = majorMapper.selectOne(new LambdaQueryWrapper<Major>()
                .eq(Major::getCollegeId, college.getCollegeId())
                .eq(Major::getMajorName, majorName.trim())
                .eq(Major::getStatus, 1)
                .last("limit 1"));
        return major == null ? null : major.getMajorId();
    }
}
