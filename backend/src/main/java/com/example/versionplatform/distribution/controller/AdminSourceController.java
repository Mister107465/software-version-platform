package com.example.versionplatform.distribution.controller;

import com.example.versionplatform.common.ApiResponse;
import com.example.versionplatform.distribution.dto.TicketDtos.SourceSaveRequest;
import com.example.versionplatform.distribution.entity.DistSource;
import com.example.versionplatform.distribution.service.DistSourceService;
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
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "管理端-分发源")
@RestController
@RequestMapping("/api/v1/admin/sources")
@RequiredArgsConstructor
@PreAuthorize("hasAuthority('source:manage')")
public class AdminSourceController {

    private final DistSourceService sourceService;

    @Operation(summary = "分发源列表")
    @GetMapping
    public ApiResponse<List<DistSource>> list() {
        return ApiResponse.ok(sourceService.listAll());
    }

    @Operation(summary = "新建分发源")
    @PostMapping
    public ApiResponse<DistSource> create(@Valid @RequestBody SourceSaveRequest request) {
        return ApiResponse.ok(sourceService.create(request));
    }

    @Operation(summary = "编辑分发源")
    @PutMapping("/{id}")
    public ApiResponse<DistSource> update(@PathVariable Long id, @Valid @RequestBody SourceSaveRequest request) {
        return ApiResponse.ok(sourceService.update(id, request));
    }

    @Operation(summary = "删除分发源")
    @DeleteMapping("/{id}")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        sourceService.delete(id);
        return ApiResponse.ok();
    }

    @Operation(summary = "健康检查")
    @PostMapping("/{id}/check")
    public ApiResponse<DistSource> check(@PathVariable Long id) {
        return ApiResponse.ok(sourceService.checkHealth(id));
    }
}
