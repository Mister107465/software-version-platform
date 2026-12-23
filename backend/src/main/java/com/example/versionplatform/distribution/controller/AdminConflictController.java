package com.example.versionplatform.distribution.controller;

import com.example.versionplatform.common.ApiResponse;
import com.example.versionplatform.distribution.dto.ConflictDtos.ConflictSaveRequest;
import com.example.versionplatform.distribution.dto.ConflictDtos.ConflictVO;
import com.example.versionplatform.distribution.service.ConflictService;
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

@Tag(name = "管理端-不兼容规则")
@RestController
@RequestMapping("/api/v1/admin/dep-conflicts")
@RequiredArgsConstructor
public class AdminConflictController {

    private final ConflictService conflictService;

    @Operation(summary = "不兼容规则列表")
    @GetMapping
    @PreAuthorize("hasAnyAuthority('dep:write','dep:publish')")
    public ApiResponse<List<ConflictVO>> list() {
        return ApiResponse.ok(conflictService.list());
    }

    @Operation(summary = "新建不兼容规则")
    @PostMapping
    @PreAuthorize("hasAuthority('dep:write')")
    public ApiResponse<ConflictVO> create(@Valid @RequestBody ConflictSaveRequest request) {
        return ApiResponse.ok(conflictService.create(request));
    }

    @Operation(summary = "编辑不兼容规则")
    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('dep:write')")
    public ApiResponse<ConflictVO> update(@PathVariable Long id, @Valid @RequestBody ConflictSaveRequest request) {
        return ApiResponse.ok(conflictService.update(id, request));
    }

    @Operation(summary = "删除不兼容规则")
    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('dep:write')")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        conflictService.delete(id);
        return ApiResponse.ok();
    }
}

