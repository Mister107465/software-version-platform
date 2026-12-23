package com.example.versionplatform.software.controller;

import com.example.versionplatform.common.ApiResponse;
import com.example.versionplatform.software.dto.SoftwareDtos.SoftwareVO;
import com.example.versionplatform.software.dto.SoftwareDtos.VersionDetailVO;
import com.example.versionplatform.software.entity.SoftwareVersion;
import com.example.versionplatform.software.service.SoftwareService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "公开-软件与版本")
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class PublicSoftwareController {

    private final SoftwareService softwareService;

    @Operation(summary = "上架软件列表")
    @GetMapping("/softwares")
    public ApiResponse<List<SoftwareVO>> softwares(@RequestParam(required = false) String keyword,
                                                   @RequestParam(required = false) String category) {
        return ApiResponse.ok(softwareService.listPublic(keyword, category));
    }

    @Operation(summary = "软件详情")
    @GetMapping("/softwares/{id}")
    public ApiResponse<SoftwareVO> software(@PathVariable Long id) {
        return ApiResponse.ok(softwareService.getPublicSoftware(id));
    }

    @Operation(summary = "软件已发布版本列表")
    @GetMapping("/softwares/{id}/versions")
    public ApiResponse<List<SoftwareVersion>> versions(@PathVariable Long id,
                                                       @RequestParam(required = false) String channel) {
        return ApiResponse.ok(softwareService.listPublicVersions(id, channel));
    }

    @Operation(summary = "版本详情（更新日志、文件哈希、依赖清单）")
    @GetMapping("/versions/{id}")
    public ApiResponse<VersionDetailVO> version(@PathVariable Long id) {
        return ApiResponse.ok(softwareService.getPublicVersionDetail(id));
    }
}

