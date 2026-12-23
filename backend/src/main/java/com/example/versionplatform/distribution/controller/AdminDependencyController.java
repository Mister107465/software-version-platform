package com.example.versionplatform.distribution.controller;

import com.example.versionplatform.common.ApiResponse;
import com.example.versionplatform.common.PageResult;
import com.example.versionplatform.distribution.dto.DistributionDtos.DepVersionDetailVO;
import com.example.versionplatform.distribution.dto.DistributionDtos.DepVersionSaveRequest;
import com.example.versionplatform.distribution.dto.DistributionDtos.PackageDetailVO;
import com.example.versionplatform.distribution.dto.DistributionDtos.PackageSaveRequest;
import com.example.versionplatform.distribution.dto.DistributionDtos.RelationRequest;
import com.example.versionplatform.distribution.entity.DepFile;
import com.example.versionplatform.distribution.entity.DepPackage;
import com.example.versionplatform.distribution.entity.DepVersion;
import com.example.versionplatform.distribution.service.DependencyService;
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

@Tag(name = "管理端-依赖管理")
@RestController
@RequestMapping("/api/v1/admin")
@RequiredArgsConstructor
public class AdminDependencyController {

    private final DependencyService dependencyService;

    @Operation(summary = "管理端依赖包分页列表")
    @GetMapping("/dep-packages")
    @PreAuthorize("hasAnyAuthority('dep:write','dep:publish')")
    public ApiResponse<PageResult<DepPackage>> packages(@RequestParam(required = false) String keyword,
                                                        @RequestParam(required = false) String category,
                                                        @RequestParam(defaultValue = "1") long pageNum,
                                                        @RequestParam(defaultValue = "10") long pageSize) {
        return ApiResponse.ok(dependencyService.pagePackages(keyword, category, pageNum, pageSize, true));
    }

    @Operation(summary = "新建依赖包")
    @PostMapping("/dep-packages")
    @PreAuthorize("hasAuthority('dep:write')")
    public ApiResponse<DepPackage> createPackage(@Valid @RequestBody PackageSaveRequest request) {
        return ApiResponse.ok(dependencyService.createPackage(request));
    }

    @Operation(summary = "编辑依赖包")
    @PutMapping("/dep-packages/{id}")
    @PreAuthorize("hasAuthority('dep:write')")
    public ApiResponse<DepPackage> updatePackage(@PathVariable Long id, @Valid @RequestBody PackageSaveRequest request) {
        return ApiResponse.ok(dependencyService.updatePackage(id, request));
    }

    @Operation(summary = "管理端依赖包详情")
    @GetMapping("/dep-packages/{id}")
    @PreAuthorize("hasAnyAuthority('dep:write','dep:publish')")
    public ApiResponse<PackageDetailVO> packageDetail(@PathVariable Long id) {
        return ApiResponse.ok(dependencyService.getAdminPackageDetail(id));
    }

    @Operation(summary = "新建依赖版本草稿")
    @PostMapping("/dep-packages/{packageId}/versions")
    @PreAuthorize("hasAuthority('dep:write')")
    public ApiResponse<DepVersion> createVersion(@PathVariable Long packageId,
                                                 @Valid @RequestBody DepVersionSaveRequest request) {
        return ApiResponse.ok(dependencyService.createVersion(packageId, request));
    }

    @Operation(summary = "管理端依赖版本详情")
    @GetMapping("/dep-versions/{id}")
    @PreAuthorize("hasAnyAuthority('dep:write','dep:publish')")
    public ApiResponse<DepVersionDetailVO> versionDetail(@PathVariable Long id) {
        return ApiResponse.ok(dependencyService.getAdminVersionDetail(id));
    }

    @Operation(summary = "编辑草稿依赖版本")
    @PutMapping("/dep-versions/{id}")
    @PreAuthorize("hasAuthority('dep:write')")
    public ApiResponse<DepVersion> updateVersion(@PathVariable Long id, @Valid @RequestBody DepVersionSaveRequest request) {
        return ApiResponse.ok(dependencyService.updateVersion(id, request));
    }

    @Operation(summary = "上传依赖文件")
    @PostMapping("/dep-versions/{id}/files")
    @PreAuthorize("hasAuthority('dep:write')")
    public ApiResponse<DepFile> uploadFile(@PathVariable Long id, @RequestPart("file") MultipartFile file) {
        return ApiResponse.ok(dependencyService.uploadFile(id, file));
    }

    @Operation(summary = "删除草稿依赖文件")
    @DeleteMapping("/dep-versions/{id}/files/{fileId}")
    @PreAuthorize("hasAuthority('dep:write')")
    public ApiResponse<Void> deleteFile(@PathVariable Long id, @PathVariable Long fileId) {
        dependencyService.deleteFile(id, fileId);
        return ApiResponse.ok();
    }

    @Operation(summary = "保存依赖版本的传递依赖")
    @PutMapping("/dep-versions/{id}/dependencies")
    @PreAuthorize("hasAuthority('dep:write')")
    public ApiResponse<Void> saveDependencies(@PathVariable Long id, @RequestBody(required = false) List<RelationRequest> relations) {
        dependencyService.saveDependencies(id, relations);
        return ApiResponse.ok();
    }

    @Operation(summary = "发布依赖版本")
    @PostMapping("/dep-versions/{id}/publish")
    @PreAuthorize("hasAuthority('dep:publish')")
    public ApiResponse<DepVersion> publish(@PathVariable Long id) {
        return ApiResponse.ok(dependencyService.publishVersion(id));
    }

    @Operation(summary = "弃用依赖版本")
    @PostMapping("/dep-versions/{id}/deprecate")
    @PreAuthorize("hasAuthority('dep:publish')")
    public ApiResponse<DepVersion> deprecate(@PathVariable Long id) {
        return ApiResponse.ok(dependencyService.deprecateVersion(id));
    }

    @Operation(summary = "召回依赖版本")
    @PostMapping("/dep-versions/{id}/yank")
    @PreAuthorize("hasAuthority('dep:publish')")
    public ApiResponse<DepVersion> yank(@PathVariable Long id) {
        return ApiResponse.ok(dependencyService.yankVersion(id));
    }
}

