package com.example.versionplatform.log.controller;

import com.example.versionplatform.common.ApiResponse;
import com.example.versionplatform.log.dto.LogDtos.LogDetailVO;
import com.example.versionplatform.log.dto.LogDtos.LogFileVO;
import com.example.versionplatform.log.service.LogService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.List;

@Tag(name = "实例日志与诊断")
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class LogController {

    private final LogService logService;

    @Operation(summary = "上传外部启动日志（.log/.txt/.gz，≤10MB）并同步规则诊断")
    @PostMapping(value = "/instances/{instanceId}/logs", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResponse<LogDetailVO> upload(@PathVariable Long instanceId, @RequestPart("file") MultipartFile file) {
        return ApiResponse.ok(logService.upload(instanceId, file));
    }

    @Operation(summary = "实例日志列表（含平台预检日志与用户上传日志）")
    @GetMapping("/instances/{instanceId}/logs")
    public ApiResponse<List<LogFileVO>> list(@PathVariable Long instanceId) {
        return ApiResponse.ok(logService.listByInstance(instanceId));
    }

    @Operation(summary = "日志详情（诊断问题列表与内容预览）")
    @GetMapping("/logs/{id}")
    public ApiResponse<LogDetailVO> detail(@PathVariable Long id) {
        return ApiResponse.ok(logService.detail(id));
    }

    @Operation(summary = "下载原始日志文件（仅本人或管理员）")
    @GetMapping("/logs/{id}/download")
    public ResponseEntity<byte[]> download(@PathVariable Long id) {
        LogService.RawFile file = logService.rawFile(id);
        ContentDisposition disposition = ContentDisposition.attachment().filename(file.fileName(), StandardCharsets.UTF_8).build();
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .contentType(MediaType.parseMediaType(file.contentType()))
                .body(file.content());
    }

    @Operation(summary = "删除日志")
    @DeleteMapping("/logs/{id}")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        logService.delete(id);
        return ApiResponse.ok();
    }
}
