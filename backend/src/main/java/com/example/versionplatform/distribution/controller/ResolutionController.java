package com.example.versionplatform.distribution.controller;

import com.example.versionplatform.common.ApiResponse;
import com.example.versionplatform.distribution.dto.ResolutionDtos.ResolvePreviewRequest;
import com.example.versionplatform.distribution.dto.ResolutionDtos.ResolutionResult;
import com.example.versionplatform.distribution.service.DependencyResolver;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "依赖解析")
@RestController
@RequestMapping("/api/v1/resolution")
@RequiredArgsConstructor
public class ResolutionController {

    private final DependencyResolver dependencyResolver;

    @Operation(summary = "预览某个软件版本的依赖解析结果（不落库）")
    @PostMapping("/preview")
    @PreAuthorize("hasAuthority('dep:resolve')")
    public ApiResponse<ResolutionResult> preview(@Valid @RequestBody ResolvePreviewRequest request) {
        return ApiResponse.ok(dependencyResolver.resolve(request.versionId(), request.manualDependencies()));
    }
}
