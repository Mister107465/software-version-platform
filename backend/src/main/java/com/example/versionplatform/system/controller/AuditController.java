package com.example.versionplatform.system.controller;

import com.example.versionplatform.common.ApiResponse;
import com.example.versionplatform.common.PageResult;
import com.example.versionplatform.system.entity.SysOperationLog;
import com.example.versionplatform.system.service.AuditService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "管理端-审计日志")
@RestController
@RequestMapping("/api/v1/admin/audit-logs")
@RequiredArgsConstructor
@PreAuthorize("hasAuthority('audit:read')")
public class AuditController {

    private final AuditService auditService;

    @Operation(summary = "审计日志分页查询")
    @GetMapping
    public ApiResponse<PageResult<SysOperationLog>> page(@RequestParam(defaultValue = "1") long pageNum,
                                                         @RequestParam(defaultValue = "10") long pageSize,
                                                         @RequestParam(required = false) String module,
                                                         @RequestParam(required = false) String keyword,
                                                         @RequestParam(required = false) String result) {
        return ApiResponse.ok(auditService.page(pageNum, pageSize, module, keyword, result));
    }
}
