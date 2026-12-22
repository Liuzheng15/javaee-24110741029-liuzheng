package com.example.labreserve.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.labreserve.common.LoginUser;
import com.example.labreserve.entity.AuditRecord;
import com.example.labreserve.mapper.AuditRecordMapper;
import com.example.labreserve.service.AuditService;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

@Service
public class AuditServiceImpl implements AuditService {

    private static final Logger log = LoggerFactory.getLogger(AuditServiceImpl.class);

    private final AuditRecordMapper auditRecordMapper;

    public AuditServiceImpl(AuditRecordMapper auditRecordMapper) {
        this.auditRecordMapper = auditRecordMapper;
    }

    @Override
    public void record(LoginUser operator, String action, String targetType, Long targetId, String detail) {
        try {
            AuditRecord record = new AuditRecord();
            record.setOperatorId(operator.getId());
            record.setOperatorName(operator.getRealName());
            record.setOperatorRole(operator.getRole() == null ? "" : operator.getRole().name());
            record.setAction(action);
            record.setTargetType(targetType);
            record.setTargetId(targetId);
            record.setDetail(detail == null ? "" : (detail.length() > 480 ? detail.substring(0, 480) : detail));
            record.setIp(currentIp());
            auditRecordMapper.insert(record);
        } catch (Exception e) {
            // 审计失败不能影响业务；但要在日志里留下痕迹
            log.error("审计日志写入失败: action={} target={}:{}", action, targetType, targetId, e);
        }
    }

    @Override
    public Page<AuditRecord> page(String action, long page, long size) {
        LambdaQueryWrapper<AuditRecord> wrapper = new LambdaQueryWrapper<>();
        if (action != null && !action.trim().isEmpty()) {
            wrapper.eq(AuditRecord::getAction, action.trim());
        }
        wrapper.orderByDesc(AuditRecord::getId);
        return auditRecordMapper.selectPage(new Page<>(page, size), wrapper);
    }

    private String currentIp() {
        try {
            ServletRequestAttributes attrs =
                    (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
            if (attrs == null) {
                return "";
            }
            HttpServletRequest request = attrs.getRequest();
            String forwarded = request.getHeader("X-Forwarded-For");
            if (forwarded != null && !forwarded.isEmpty()) {
                return forwarded.split(",")[0].trim();
            }
            return request.getRemoteAddr();
        } catch (Exception e) {
            return "";
        }
    }
}
