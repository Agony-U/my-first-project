package com.jxust.grade.service;

import com.jxust.grade.common.BizException;
import com.jxust.grade.dto.CourseForm;
import com.jxust.grade.entity.Course;
import com.jxust.grade.entity.Department;
import com.jxust.grade.mapper.CourseMapper;
import com.jxust.grade.mapper.DepartmentMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** CourseService 纯单元测试：mock Mapper，QueryWrapper 字符串列名，不依赖 TableInfo 缓存。 */
class CourseServiceTest {

    private CourseMapper courseMapper;
    private DepartmentMapper departmentMapper;
    private CourseService courseService;

    @BeforeEach
    void setUp() {
        courseMapper = mock(CourseMapper.class);
        departmentMapper = mock(DepartmentMapper.class);
        when(courseMapper.selectCount(any())).thenReturn(0L);
        Department dept = new Department();
        dept.setId(1L);
        when(departmentMapper.selectById(any())).thenReturn(dept);
        when(courseMapper.insert(any(Course.class))).thenAnswer(inv -> {
            inv.getArgument(0, Course.class).setId(10L);
            return 1;
        });
        courseService = new CourseService(courseMapper, departmentMapper);
    }

    private CourseForm form(String code, BigDecimal credit, String category, int usual, int experiment, int last) {
        return new CourseForm(code, "高等数学", credit, 32, category, 1L, usual, experiment, last);
    }

    private CourseForm validForm() {
        return form("C001", new BigDecimal("2.0"), "PUBLIC_REQUIRED", 20, 20, 60);
    }

    @Test
    void createWithWeightSumNot100Throws() {
        assertThatThrownBy(() -> courseService.create(form("C001", new BigDecimal("2.0"), "PUBLIC_REQUIRED", 20, 20, 50)))
                .isInstanceOf(BizException.class)
                .hasMessage("成绩权重之和必须为100");
        verify(courseMapper, never()).insert(any(Course.class));
    }

    @Test
    void createWithWeightOutOfRangeThrows() {
        assertThatThrownBy(() -> courseService.create(form("C001", new BigDecimal("2.0"), "PUBLIC_REQUIRED", -1, 21, 80)))
                .isInstanceOf(BizException.class)
                .hasMessage("成绩权重必须在0到100之间");
        verify(courseMapper, never()).insert(any(Course.class));
    }

    @Test
    void createWithValidWeightsInsertsCourse() {
        Course created = courseService.create(validForm());
        assertThat(created.getId()).isEqualTo(10L);
        assertThat(created.getUsualWeight()).isEqualTo(20);
        assertThat(created.getExperimentWeight()).isEqualTo(20);
        assertThat(created.getFinalWeight()).isEqualTo(60);
        assertThat(created.getCategory()).isEqualTo("PUBLIC_REQUIRED");
        verify(courseMapper).insert(any(Course.class));
    }

    @Test
    void createWithZeroCreditThrows() {
        assertThatThrownBy(() -> courseService.create(form("C001", BigDecimal.ZERO, "PUBLIC_REQUIRED", 20, 20, 60)))
                .isInstanceOf(BizException.class)
                .hasMessage("学分必须大于0");
        verify(courseMapper, never()).insert(any(Course.class));
    }

    @Test
    void createWithCategoryOutsideSchemaEnumThrows() {
        assertThatThrownBy(() -> courseService.create(form("C001", new BigDecimal("2.0"), "公共必修", 20, 20, 60)))
                .isInstanceOf(BizException.class)
                .hasMessage("课程类别不合法");
    }

    @Test
    void createWithDuplicateCodeThrows() {
        when(courseMapper.selectCount(any())).thenReturn(1L);
        assertThatThrownBy(() -> courseService.create(validForm()))
                .isInstanceOf(BizException.class)
                .hasMessage("编码已存在");
        verify(courseMapper, never()).insert(any(Course.class));
    }

    @Test
    void updateWithInvalidWeightSumThrows() {
        Course existing = new Course();
        existing.setId(10L);
        when(courseMapper.selectById(10L)).thenReturn(existing);
        assertThatThrownBy(() -> courseService.update(10L, form("C001", new BigDecimal("2.0"), "PUBLIC_REQUIRED", 30, 30, 30)))
                .isInstanceOf(BizException.class)
                .hasMessage("成绩权重之和必须为100");
        verify(courseMapper, never()).updateById(any(Course.class));
    }

    @Test
    void deleteReferencedByTeachingClassThrows() {
        Course existing = new Course();
        existing.setId(10L);
        when(courseMapper.selectById(10L)).thenReturn(existing);
        when(courseMapper.countTeachingClasses(10L)).thenReturn(1L);
        assertThatThrownBy(() -> courseService.delete(10L))
                .isInstanceOf(BizException.class)
                .hasMessage("存在关联数据，无法删除");
        verify(courseMapper, never()).deleteById(10L);
    }
}
