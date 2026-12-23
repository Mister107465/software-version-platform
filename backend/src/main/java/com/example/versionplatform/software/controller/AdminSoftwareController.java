package com.example.versionplatform.software.controller;

import com.example.versionplatform.common.ApiResponse;
import com.example.versionplatform.distribution.dto.DistributionDtos.RelationRequest;
import com.example.versionplatform.software.dto.SoftwareDtos.ReviewRequest;
import com.example.versionplatform.software.dto.SoftwareDtos.SoftwareSaveRequest;
import com.example.versionplatform.software.dto.SoftwareDtos.SoftwareVO;
import com.example.versionplatform.software.dto.SoftwareDtos.VersionDetailVO;
import com.example.versionplatform.software.dto.SoftwareDtos.VersionSaveRequest;
import com.example.versionplatform.software.entity.SoftwareVersion;
import com.example.versionplatform.software.entity.VersionFile;
import com.example.versionplatform.software.service.SoftwareService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@Tag(name = "管理端-软件与版本")
@RestController
@RequestMapping("/api/v1/admin")
@RequiredArgsConstructor
public class AdminSoftwareController {

    private final SoftwareService softwareService;

    @Operation(summary = "管理端软件列表（含归档）")
    @GetMapping("/softwares")
    @PreAuthorize("hasAnyAuthority('version:write','version:review','version:publish')")
    public ApiResponse<List<SoftwareVO>> softwares(@RequestParam(required = false) String keyword,
                                                   @RequestParam(required = false) String category) {
        return ApiResponse.ok(softwareService.listAdmin(keyword, category));
    }

    @Operation(summary = "管理端软件详情")
    @GetMapping("/softwares/{id}")
    @PreAuthorize("hasAnyAuthority('version:write','version:review','version:publish')")
    public ApiResponse<SoftwareVO> software(@PathVariable Long id) {
        return ApiResponse.ok(softwareService.getAdminSoftware(id));
    }

    @Operation(summary = "新建软件")
    @PostMapping("/softwares")
    @PreAuthorize("hasAuthority('version:write')")
    public ApiResponse<SoftwareVO> createSoftware(@Valid @RequestBody SoftwareSaveRequest request) {
        return ApiResponse.ok(softwareService.createSoftware(request));
    }

    @Operation(summary = "编辑软件")
    @PutMapping("/softwares/{id}")
    @PreAuthorize("hasAuthority('version:write')")
    public ApiResponse<SoftwareVO> updateSoftware(@PathVariable Long id, @Valid @RequestBody SoftwareSaveRequest request) {
        return ApiResponse.ok(softwareService.updateSoftware(id, request));
    }

    @Operation(summary = "管理端版本列表（可按状态筛选）")
    @GetMapping("/versions")
    @PreAuthorize("hasAnyAuthority('version:write','version:review','version:publish')")
    public ApiResponse<List<SoftwareVersion>> versions(@RequestParam(required = false) Long softwareId,
                                                       @RequestParam(required = false) String status,
                                                       @RequestParam(required = false) String channel,
                                                       @RequestParam(required = false) String keyword) {
        return ApiResponse.ok(softwareService.listAdminVersions(softwareId, status, channel, keyword));
    }

    @Operation(summary = "管理端版本详情（含文件、依赖、审核记录）")
    @GetMapping("/versions/{id}")
    @PreAuthorize("hasAnyAuthority('version:write','version:review','version:publish')")
    public ApiResponse<VersionDetailVO> version(@PathVariable Long id) {
        return ApiResponse.ok(softwareService.getAdminVersionDetail(id));
    }

    @Operation(summary = "创建版本草稿")
    @PostMapping("/softwares/{softwareId}/versions")
    @PreAuthorize("hasAuthority('version:write')")
    public ApiResponse<SoftwareVersion> createVersion(@PathVariable Long softwareId,
                                                      @Valid @RequestBody VersionSaveRequest request) {
        return ApiResponse.ok(softwareService.createVersion(softwareId, request));
    }

    @Operation(summary = "编辑草稿版本")
    @PutMapping("/versions/{id}")
    @PreAuthorize("hasAuthority('version:write')")
    public ApiResponse<SoftwareVersion> updateVersion(@PathVariable Long id,
                                                      @Valid @RequestBody VersionSaveRequest request) {
        return ApiResponse.ok(softwareService.updateVersion(id, request));
    }

    @Operation(summary = "上传版本制品文件")
    @PostMapping("/versions/{id}/files")
    @PreAuthorize("hasAuthority('version:write')")
    public ApiResponse<VersionFile> uploadFile(@PathVariable Long id,
                                               @RequestPart("file") MultipartFile file,
                                               @RequestParam(defaultValue = "false") boolean primary) {
        return ApiResponse.ok(softwareService.uploadVersionFile(id, file, primary));
    }

    @Operation(summary = "删除草稿版本文件")
    @DeleteMapping("/versions/{id}/files/{fileId}")
    @PreAuthorize("hasAuthority('version:write')")
    public ApiResponse<Void> deleteFile(@PathVariable Long id, @PathVariable Long fileId) {
        softwareService.deleteVersionFile(id, fileId);
        return ApiResponse.ok();
    }

    @Operation(summary = "保存版本依赖声明")
    @PutMapping("/versions/{id}/dependencies")
    @PreAuthorize("hasAuthority('version:write')")
    public ApiResponse<Void> saveDependencies(@PathVariable Long id, @RequestBody(required = false) List<RelationRequest> relations) {
        softwareService.saveDependencies(id, relations);
        return ApiResponse.ok();
    }

    @Operation(summary = "提交审核")
    @PostMapping("/versions/{id}/submit")
    @PreAuthorize("hasAuthority('version:submit')")
    public ApiResponse<SoftwareVersion> submit(@PathVariable Long id) {
        return ApiResponse.ok(softwareService.submitVersion(id));
    }

    @Operation(summary = "审核通过/驳回")
    @PostMapping("/versions/{id}/review")
    @PreAuthorize("hasAuthority('version:review')")
    public ApiResponse<SoftwareVersion> review(@PathVariable Long id, @Valid @RequestBody ReviewRequest request) {
        return ApiResponse.ok(softwareService.reviewVersion(id, request));
    }

    @Operation(summary = "发布已通过审核的版本")
    @PostMapping("/versions/{id}/release")
    @PreAuthorize("hasAuthority('version:publish')")
    public ApiResponse<SoftwareVersion> release(@PathVariable Long id) {
        return ApiResponse.ok(softwareService.releaseVersion(id));
    }

    @Operation(summary = "弃用版本")
    @PostMapping("/versions/{id}/deprecate")
    @PreAuthorize("hasAuthority('version:publish')")
    public ApiResponse<SoftwareVersion> deprecate(@PathVariable Long id) {
        return ApiResponse.ok(softwareService.deprecateVersion(id));
    }

    @Operation(summary = "召回版本")
    @PostMapping("/versions/{id}/yank")
    @PreAuthorize("hasAuthority('version:publish')")
    public ApiResponse<SoftwareVersion> yank(@PathVariable Long id) {
        return ApiResponse.ok(softwareService.yankVersion(id));
    }
}

