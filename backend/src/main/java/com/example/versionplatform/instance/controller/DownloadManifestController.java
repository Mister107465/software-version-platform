package com.example.versionplatform.instance.controller;

import com.example.versionplatform.common.ApiResponse;
import com.example.versionplatform.instance.service.LaunchService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@Tag(name = "分发下载")
@RestController
@RequestMapping("/api/v1/downloads")
@RequiredArgsConstructor
public class DownloadManifestController {

    private final LaunchService launchService;

    @Operation(summary = "生成实例的批量下载清单（含短时效票据、相对路径与校验和）")
    @GetMapping("/manifest")
    public ApiResponse<Map<String, Object>> manifest(@RequestParam Long instanceId) {
        return ApiResponse.ok(launchService.downloadManifest(instanceId));
    }
}
