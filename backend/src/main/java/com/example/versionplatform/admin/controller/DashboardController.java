package com.example.versionplatform.admin.controller;

import com.example.versionplatform.admin.dto.DashboardVO;
import com.example.versionplatform.admin.service.DashboardService;
import com.example.versionplatform.common.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "管理端-概览统计")
@RestController
@RequestMapping("/api/v1/admin/dashboard")
@RequiredArgsConstructor
public class DashboardController {

    private final DashboardService dashboardService;

    @Operation(summary = "平台统计与下载趋势")
    @GetMapping("/stats")
    @PreAuthorize("hasAuthority('dashboard:view')")
    public ApiResponse<DashboardVO> stats() {
        return ApiResponse.ok(dashboardService.stats());
    }
}
