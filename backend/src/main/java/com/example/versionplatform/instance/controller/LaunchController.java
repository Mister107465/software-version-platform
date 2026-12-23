package com.example.versionplatform.instance.controller;

import com.example.versionplatform.common.ApiResponse;
import com.example.versionplatform.instance.dto.InstanceDtos.LaunchPrecheckReport;
import com.example.versionplatform.instance.dto.InstanceDtos.LaunchRecordVO;
import com.example.versionplatform.instance.service.LaunchService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.util.List;

@Tag(name = "启动预检与编排")
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class LaunchController {

    private final LaunchService launchService;

    @Operation(summary = "启动预检（不生成启动记录）")
    @PostMapping("/instances/{instanceId}/launch/precheck")
    public ApiResponse<LaunchPrecheckReport> precheck(@PathVariable Long instanceId) {
        return ApiResponse.ok(launchService.precheck(instanceId));
    }

    @Operation(summary = "生成启动编排记录（预检失败也会记录，但不产出可执行内容）")
    @PostMapping("/instances/{instanceId}/launch")
    public ApiResponse<LaunchRecordVO> launch(@PathVariable Long instanceId) {
        return ApiResponse.ok(launchService.launch(instanceId));
    }

    @Operation(summary = "实例的启动记录列表")
    @GetMapping("/instances/{instanceId}/launch-records")
    public ApiResponse<List<LaunchRecordVO>> records(@PathVariable Long instanceId) {
        return ApiResponse.ok(launchService.listRecords(instanceId));
    }

    @Operation(summary = "启动记录详情")
    @GetMapping("/launch-records/{id}")
    public ApiResponse<LaunchRecordVO> record(@PathVariable Long id) {
        return ApiResponse.ok(launchService.getRecord(id));
    }

    @Operation(summary = "导出启动清单 JSON 或 Shell 脚本模板（仅作参考，平台不执行）")
    @GetMapping("/launch-records/{id}/export")
    public ResponseEntity<byte[]> export(@PathVariable Long id, @RequestParam(defaultValue = "json") String format) {
        LaunchService.ExportFile file = launchService.export(id, format);
        ContentDisposition disposition = ContentDisposition.attachment().filename(file.fileName(), StandardCharsets.UTF_8).build();
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .contentType(MediaType.parseMediaType(file.contentType()))
                .body(file.content());
    }
}

