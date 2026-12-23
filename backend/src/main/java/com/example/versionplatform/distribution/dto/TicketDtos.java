package com.example.versionplatform.distribution.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;

public final class TicketDtos {

    private TicketDtos() {
    }

    public record TicketRequest(
            @NotBlank(message = "文件类型不能为空")
            @Pattern(regexp = "VERSION_FILE|DEP_FILE", message = "文件类型只能是 VERSION_FILE 或 DEP_FILE")
            String fileType,
            @NotNull(message = "文件 ID 不能为空") Long fileId,
            Long instanceId) {
    }

    public record SourceOption(String name, String type, String baseUrl, Integer priority) {
    }

    public record TicketResponse(String url, String fileType, Long fileId, String fileName, long size,
                                 String sha256, String sha1, String md5, long expiresAt, int expireSeconds,
                                 String sourceName, List<SourceOption> sources) {
    }

    public record SourceSaveRequest(
            @NotBlank(message = "分发源名称不能为空") @Size(max = 128) String name,
            @NotBlank(message = "类型不能为空")
            @Pattern(regexp = "LOCAL|HTTP|MINIO|CDN|NGINX", message = "类型只能是 LOCAL、HTTP、MINIO、CDN、NGINX")
            String type,
            @Size(max = 512) String baseUrl,
            @Size(max = 128) String bucket,
            @NotNull(message = "优先级不能为空") Integer priority,
            @NotBlank(message = "状态不能为空")
            @Pattern(regexp = "ENABLED|DISABLED", message = "状态只能是 ENABLED 或 DISABLED")
            String status) {
    }
}
