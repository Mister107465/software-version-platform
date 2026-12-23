package com.example.versionplatform.system.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.versionplatform.common.PageResult;
import com.example.versionplatform.security.UserPrincipal;
import com.example.versionplatform.security.SecurityUtil;
import com.example.versionplatform.system.entity.SysOperationLog;
import com.example.versionplatform.system.mapper.SysOperationLogMapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
public class AuditService {

    private final SysOperationLogMapper logMapper;
    private final ObjectMapper objectMapper;

    public void record(String module, String action, String targetType, Object targetId, Object detail) {
        UserPrincipal principal = SecurityUtil.currentUserOrNull();
        recordInternal(principal == null ? null : principal.getId(),
                principal == null ? null : principal.getUsername(),
                module, action, targetType, targetId, detail, "SUCCESS");
    }

    public void recordAs(String operatorName, Long operatorId, String result,
                         String module, String action, String targetType, Object targetId, Object detail) {
        recordInternal(operatorId, operatorName, module, action, targetType, targetId, detail, result);
    }

    private void recordInternal(Long operatorId, String operatorName, String module, String action,
                                String targetType, Object targetId, Object detail, String result) {
        SysOperationLog log = new SysOperationLog();
        log.setOperatorId(operatorId);
        log.setOperatorName(operatorName);
        log.setModule(module);
        log.setAction(action);
        log.setTargetType(targetType);
        log.setTargetId(targetId == null ? null : String.valueOf(targetId));
        log.setDetailJson(toJson(detail));
        log.setResult(result);
        log.setCreatedAt(LocalDateTime.now());
        try {
            ServletRequestAttributes attrs = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
            if (attrs != null) {
                HttpServletRequest request = attrs.getRequest();
                String forwarded = request.getHeader("X-Forwarded-For");
                log.setIp(StringUtils.hasText(forwarded) ? forwarded.split(",")[0].trim() : request.getRemoteAddr());
                String ua = request.getHeader("User-Agent");
                log.setUserAgent(ua != null && ua.length() > 500 ? ua.substring(0, 500) : ua);
            }
        } catch (Exception ignored) {
            // 审计日志记录失败不影响主流程
        }
        logMapper.insert(log);
    }

    private String toJson(Object detail) {
        if (detail == null) {
            return null;
        }
        try {
            String json = detail instanceof String s ? s : objectMapper.writeValueAsString(detail);
            return json.length() > 4000 ? json.substring(0, 4000) : json;
        } catch (Exception e) {
            return String.valueOf(detail);
        }
    }

    public PageResult<SysOperationLog> page(long pageNum, long pageSize, String module, String keyword, String result) {
        long pn = Math.max(1, pageNum);
        long ps = Math.min(100, Math.max(1, pageSize));
        LambdaQueryWrapper<SysOperationLog> wrapper = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(module)) {
            wrapper.eq(SysOperationLog::getModule, module.trim());
        }
        if (StringUtils.hasText(result)) {
            wrapper.eq(SysOperationLog::getResult, result.trim());
        }
        if (StringUtils.hasText(keyword)) {
            String kw = keyword.trim();
            wrapper.and(w -> w.like(SysOperationLog::getOperatorName, kw)
                    .or().like(SysOperationLog::getAction, kw)
                    .or().like(SysOperationLog::getTargetId, kw)
                    .or().like(SysOperationLog::getDetailJson, kw));
        }
        wrapper.orderByDesc(SysOperationLog::getId);
        return PageResult.of(logMapper.selectPage(new Page<>(pn, ps), wrapper));
    }
}

