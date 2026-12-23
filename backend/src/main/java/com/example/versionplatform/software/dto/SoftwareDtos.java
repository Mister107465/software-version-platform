package com.example.versionplatform.software.dto;

import com.example.versionplatform.distribution.dto.DistributionDtos.DependencyViewVO;
import com.example.versionplatform.software.entity.SoftwareVersion;
import com.example.versionplatform.software.entity.VersionFile;
import com.example.versionplatform.software.entity.VersionReview;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public final class SoftwareDtos {

    private SoftwareDtos() {
    }

    public record SoftwareSaveRequest(
            @NotBlank(message = "软件编码不能为空")
            @Pattern(regexp = "^[a-z0-9][a-z0-9_-]{1,63}$", message = "软件编码需为 2-64 位小写字母、数字、短横线或下划线")
            String code,
            @NotBlank(message = "软件名称不能为空") @Size(max = 128, message = "名称最多 128 个字符") String name,
            @Size(max = 255, message = "简介最多 255 个字符") String summary,
            @Size(max = 20000, message = "详细描述过长") String description,
            @Size(max = 512, message = "图标地址过长") String iconUrl,
            @Size(max = 32) String category,
            @Pattern(regexp = "ACTIVE|ARCHIVED", message = "状态只能是 ACTIVE 或 ARCHIVED") String status) {
    }

    public record SoftwareVO(Long id, String code, String name, String summary, String description, String iconUrl,
                             String category, String status, Long createdBy, LocalDateTime createdAt,
                             LocalDateTime updatedAt, long versionCount, String latestVersion) {
    }

    public record VersionSaveRequest(
            @NotBlank(message = "版本号不能为空")
            @Pattern(regexp = "^[0-9]+\\.[0-9]+\\.[0-9]+([-+][0-9A-Za-z.-]+)?$",
                    message = "版本号需为语义化版本，如 1.2.0 或 1.2.0-beta.1")
            String versionNo,
            @NotBlank(message = "发布通道不能为空")
            @Pattern(regexp = "STABLE|BETA|ALPHA", message = "通道只能是 STABLE、BETA 或 ALPHA")
            String channel,
            @Size(max = 50000, message = "更新日志过长") String releaseNotes,
            LocalDate releaseDate) {
    }

    public record ReviewRequest(@NotNull(message = "请给出审核结论") Boolean approved,
                                @Size(max = 1000, message = "审核意见最多 1000 个字符") String comment) {
    }

    public record VersionDetailVO(SoftwareVersion version, SoftwareVO software, List<VersionFile> files,
                                  List<DependencyViewVO> dependencies, List<VersionReview> reviews,
                                  long downloadCount) {
    }
}

