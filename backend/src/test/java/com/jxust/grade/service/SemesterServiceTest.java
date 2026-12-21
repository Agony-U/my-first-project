package com.jxust.grade.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.jxust.grade.common.BizException;
import com.jxust.grade.dto.SemesterForm;
import com.jxust.grade.entity.Semester;
import com.jxust.grade.mapper.SemesterMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** SemesterService 纯单元测试：is_current 全表唯一、选课窗口校验。 */
class SemesterServiceTest {

    private SemesterMapper semesterMapper;
    private SemesterService semesterService;

    @BeforeEach
    void setUp() {
        semesterMapper = mock(SemesterMapper.class);
        when(semesterMapper.selectCount(any())).thenReturn(0L);
        semesterService = new SemesterService(semesterMapper);
    }

    private SemesterForm form(String name, int isCurrent) {
        return new SemesterForm(name, LocalDate.of(2025, 9, 1), LocalDate.of(2026, 1, 15),
                LocalDateTime.of(2025, 8, 20, 8, 0), LocalDateTime.of(2025, 8, 25, 18, 0), isCurrent);
    }

    @Test
    @SuppressWarnings("unchecked")
    void createCurrentSemesterClearsPreviousCurrent() {
        Semester created = semesterService.create(form("2025-2026-1", 1));

        ArgumentCaptor<Semester> clearCaptor = ArgumentCaptor.forClass(Semester.class);
        ArgumentCaptor<QueryWrapper<Semester>> wrapperCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(semesterMapper).update(clearCaptor.capture(), wrapperCaptor.capture());
        assertThat(clearCaptor.getValue().getIsCurrent()).isEqualTo(0);
        assertThat(wrapperCaptor.getValue().getSqlSegment()).contains("is_current");
        assertThat(wrapperCaptor.getValue().getParamNameValuePairs()).containsValue(1);

        ArgumentCaptor<Semester> insertCaptor = ArgumentCaptor.forClass(Semester.class);
        verify(semesterMapper).insert(insertCaptor.capture());
        assertThat(insertCaptor.getValue().getIsCurrent()).isEqualTo(1);
        assertThat(created.getName()).isEqualTo("2025-2026-1");
    }

    @Test
    void createNonCurrentSemesterDoesNotClear() {
        semesterService.create(form("2024-2025-2", 0));
        verify(semesterMapper, never()).update(any(), any());
        ArgumentCaptor<Semester> insertCaptor = ArgumentCaptor.forClass(Semester.class);
        verify(semesterMapper).insert(insertCaptor.capture());
        assertThat(insertCaptor.getValue().getIsCurrent()).isEqualTo(0);
    }

    @Test
    void createWithSelectionStartAfterEndThrows() {
        SemesterForm bad = new SemesterForm("2025-2026-1", LocalDate.of(2025, 9, 1), LocalDate.of(2026, 1, 15),
                LocalDateTime.of(2025, 8, 26, 8, 0), LocalDateTime.of(2025, 8, 25, 18, 0), 0);
        assertThatThrownBy(() -> semesterService.create(bad))
                .isInstanceOf(BizException.class)
                .hasMessage("选课开始时间不能晚于选课结束时间");
        verify(semesterMapper, never()).insert(any(Semester.class));
    }

    @Test
    @SuppressWarnings("unchecked")
    void updateToCurrentClearsOthersExcludingSelf() {
        Semester existing = new Semester();
        existing.setId(3L);
        existing.setName("2025-2026-1");
        existing.setIsCurrent(0);
        when(semesterMapper.selectById(3L)).thenReturn(existing);

        semesterService.update(3L, form("2025-2026-1", 1));

        ArgumentCaptor<Semester> clearCaptor = ArgumentCaptor.forClass(Semester.class);
        ArgumentCaptor<QueryWrapper<Semester>> wrapperCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(semesterMapper).update(clearCaptor.capture(), wrapperCaptor.capture());
        assertThat(clearCaptor.getValue().getIsCurrent()).isEqualTo(0);
        // QueryWrapper 参数在 getSqlSegment() 渲染时才惰性写入 paramNameValuePairs，先断言 SQL 片段
        assertThat(wrapperCaptor.getValue().getSqlSegment()).contains("is_current");
        assertThat(wrapperCaptor.getValue().getParamNameValuePairs()).containsValue(1);
        assertThat(wrapperCaptor.getValue().getParamNameValuePairs()).containsValue(3L);

        ArgumentCaptor<Semester> updateCaptor = ArgumentCaptor.forClass(Semester.class);
        verify(semesterMapper).updateById(updateCaptor.capture());
        assertThat(updateCaptor.getValue().getIsCurrent()).isEqualTo(1);
    }

    @Test
    void createWithDuplicateNameThrows() {
        when(semesterMapper.selectCount(any())).thenReturn(1L);
        assertThatThrownBy(() -> semesterService.create(form("2025-2026-1", 0)))
                .isInstanceOf(BizException.class)
                .hasMessage("编码已存在");
        verify(semesterMapper, never()).insert(any(Semester.class));
    }

    @Test
    void deleteReferencedByTeachingClassThrows() {
        Semester existing = new Semester();
        existing.setId(3L);
        when(semesterMapper.selectById(3L)).thenReturn(existing);
        when(semesterMapper.countTeachingClasses(3L)).thenReturn(1L);
        assertThatThrownBy(() -> semesterService.delete(3L))
                .isInstanceOf(BizException.class)
                .hasMessage("存在关联数据，无法删除");
        verify(semesterMapper, never()).deleteById(3L);
    }
}
