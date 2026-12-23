package com.example.versionplatform.distribution.controller;

import com.example.versionplatform.common.ApiResponse;
import com.example.versionplatform.common.PageResult;
import com.example.versionplatform.distribution.dto.DistributionDtos.DepVersionDetailVO;
import com.example.versionplatform.distribution.dto.DistributionDtos.PackageDetailVO;
import com.example.versionplatform.distribution.entity.DepPackage;
import com.example.versionplatform.distribution.service.DependencyService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "公开-依赖库")
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class PublicDependencyController {

    private final DependencyService dependencyService;

    @Operation(summary = "依赖包分页检索")
    @GetMapping("/dep-packages")
    public ApiResponse<PageResult<DepPackage>> packages(@RequestParam(required = false) String keyword,
                                                        @RequestParam(required = false) String category,
                                                        @RequestParam(defaultValue = "1") long pageNum,
                                                        @RequestParam(defaultValue = "12") long pageSize) {
        return ApiResponse.ok(dependencyService.pagePackages(keyword, category, pageNum, pageSize, false));
    }

    @Operation(summary = "依赖包详情（含已发布版本）")
    @GetMapping("/dep-packages/{id}")
    public ApiResponse<PackageDetailVO> packageDetail(@PathVariable Long id) {
        return ApiResponse.ok(dependencyService.getPublicPackageDetail(id));
    }

    @Operation(summary = "依赖版本详情（文件、传递依赖）")
    @GetMapping("/dep-versions/{id}")
    public ApiResponse<DepVersionDetailVO> versionDetail(@PathVariable Long id) {
        return ApiResponse.ok(dependencyService.getPublicVersionDetail(id));
    }
}

