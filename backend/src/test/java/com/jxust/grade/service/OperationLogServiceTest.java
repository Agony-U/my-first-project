package com.jxust.grade.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.jxust.grade.common.PageResult;
import com.jxust.grade.dto.OperationLogView;
import com.jxust.grade.entity.SysOperationLog;
import com.jxust.grade.entity.SysUser;
import com.jxust.grade.mapper.SysOperationLogMapper;
import com.jxust.grade.mapper.SysUserMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** OperationLogService 纯单元测试：分页包装、操作人姓名解析、module 过滤、空页跳过用户查询。 */
class OperationLogServiceTest {

    private SysOperationLogMapper sysOperationLogMapper;
    private SysUserMapper sysUserMapper;
    private OperationLogService service;

    @BeforeEach
    void setUp() {
        sysOperationLogMapper = mock(SysOperationLogMapper.class);
        sysUserMapper = mock(SysUserMapper.class);
        service = new OperationLogService(sysOperationLogMapper, sysUserMapper);
    }

    private SysOperationLog log(Long id, Long operatorId, String module, String action) {
        SysOperationLog l = new SysOperationLog();
        l.setId(id);
        l.setOperatorId(operatorId);
        l.setModule(module);
        l.setAction(action);
        l.setDetail("detail");
        l.setIp("127.0.0.1");
        l.setCreatedAt(LocalDateTime.now());
        return l;
    }

    private void stubPage(List<SysOperationLog> records, long total) {
        when(sysOperationLogMapper.selectPage(any(), any())).thenAnswer(inv -> {
            Page<SysOperationLog> p = inv.getArgument(0);
            p.setRecords(records);
            p.setTotal(total);
            return p;
        });
    }

    @Test
    void pageResolvesOperatorName() {
        stubPage(List.of(log(1L, 1L, "成绩管理", "审核成绩")), 1);
        SysUser u = new SysUser();
        u.setId(1L);
        u.setRealName("系统管理员");
        when(sysUserMapper.selectBatchIds(any())).thenReturn(List.of(u));

        PageResult<OperationLogView> result = service.page(1, 10, null);
        assertThat(result.total()).isEqualTo(1);
        assertThat(result.records()).hasSize(1);
        OperationLogView v = result.records().get(0);
        assertThat(v.operatorName()).isEqualTo("系统管理员");
        assertThat(v.module()).isEqualTo("成绩管理");
        assertThat(v.action()).isEqualTo("审核成绩");
        assertThat(v.ip()).isEqualTo("127.0.0.1");
    }

    @Test
    void pageEmptySkipsUserLookup() {
        stubPage(List.of(), 0);
        PageResult<OperationLogView> result = service.page(1, 10, null);
        assertThat(result.records()).isEmpty();
        assertThat(result.total()).isZero();
        verify(sysUserMapper, never()).selectBatchIds(any());
    }

    @Test
    @SuppressWarnings({"rawtypes", "unchecked"})
    void pageFiltersByModule() {
        stubPage(List.of(), 0);
        service.page(1, 10, "成绩异议");
        ArgumentCaptor<QueryWrapper> captor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(sysOperationLogMapper).selectPage(any(), captor.capture());
        QueryWrapper wrapper = captor.getValue();
        wrapper.getSqlSegment(); // 触发参数渲染（paramNameValuePairs 惰性填充）
        assertThat(wrapper.getParamNameValuePairs()).containsValue("成绩异议");
    }

    @Test
    void pageNullOperatorNameWhenUserMissing() {
        stubPage(List.of(log(2L, 99L, "成绩管理", "修改已发布成绩")), 1);
        when(sysUserMapper.selectBatchIds(any())).thenReturn(List.of());
        PageResult<OperationLogView> result = service.page(1, 10, null);
        assertThat(result.records().get(0).operatorName()).isNull();
    }
}