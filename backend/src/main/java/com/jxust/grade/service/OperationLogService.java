package com.jxust.grade.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.jxust.grade.common.PageResult;
import com.jxust.grade.dto.OperationLogView;
import com.jxust.grade.entity.SysOperationLog;
import com.jxust.grade.entity.SysUser;
import com.jxust.grade.mapper.SysOperationLogMapper;
import com.jxust.grade.mapper.SysUserMapper;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/** 操作日志查询（ADMIN 只读分页，附操作人姓名）。日志由 LogAspect 写入，本服务只读。 */
@Service
public class OperationLogService {

    private final SysOperationLogMapper sysOperationLogMapper;
    private final SysUserMapper sysUserMapper;

    public OperationLogService(SysOperationLogMapper sysOperationLogMapper, SysUserMapper sysUserMapper) {
        this.sysOperationLogMapper = sysOperationLogMapper;
        this.sysUserMapper = sysUserMapper;
    }

    public PageResult<OperationLogView> page(int page, int size, String module) {
        QueryWrapper<SysOperationLog> wrapper = new QueryWrapper<>();
        if (module != null && !module.isBlank()) {
            wrapper.eq("module", module);
        }
        wrapper.orderByDesc("id");
        Page<SysOperationLog> result = sysOperationLogMapper.selectPage(new Page<>(page, size), wrapper);
        List<SysOperationLog> records = result.getRecords();
        List<Long> operatorIds = records.stream().map(SysOperationLog::getOperatorId)
                .filter(Objects::nonNull).distinct().toList();
        Map<Long, SysUser> userById = operatorIds.isEmpty() ? Map.of()
                : sysUserMapper.selectBatchIds(operatorIds).stream()
                        .collect(Collectors.toMap(SysUser::getId, Function.identity()));
        List<OperationLogView> views = records.stream().map(log -> {
            SysUser u = log.getOperatorId() == null ? null : userById.get(log.getOperatorId());
            return new OperationLogView(log.getId(), log.getOperatorId(),
                    u == null ? null : u.getRealName(), log.getModule(), log.getAction(),
                    log.getDetail(), log.getIp(), log.getCreatedAt());
        }).toList();
        return PageResult.of(views, result.getTotal(), page, size);
    }
}