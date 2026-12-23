package com.example.versionplatform.instance.dto;

import com.example.versionplatform.distribution.dto.ResolutionDtos.ResolutionResult;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;
import java.util.List;

public final class InstanceDtos {

    private InstanceDtos() {
    }

    public record InstanceCreateRequest(
            @NotBlank(message = "实例名称不能为空") @Size(max = 128, message = "实例名称最多 128 个字符") String name,
            @NotNull(message = "请选择软件") Long softwareId,
            @NotNull(message = "请选择软件版本") Long versionId,
            @Size(max = 500, message = "备注最多 500 个字符") String description,
            @Pattern(regexp = "PRIVATE|PUBLIC", message = "可见性只能是 PRIVATE 或 PUBLIC") String visibility) {
    }

    public record InstanceUpdateRequest(
            @NotBlank(message = "实例名称不能为空") @Size(max = 128, message = "实例名称最多 128 个字符") String name,
            @Size(max = 500, message = "备注最多 500 个字符") String description,
            @Pattern(regexp = "PRIVATE|PUBLIC", message = "可见性只能是 PRIVATE 或 PUBLIC") String visibility) {
    }

    public record VersionSwitchRequest(@NotNull(message = "请选择目标版本") Long versionId) {
    }

    public record ManualDependencyRequest(@NotNull(message = "请选择依赖包") Long packageId,
                                          @NotNull(message = "请选择依赖版本") Long versionId) {
    }

    public record InstanceVO(Long id, Long ownerId, String name, Long softwareId, String softwareName, String softwareCode,
                             Long versionId, String versionNo, String versionChannel, String versionStatus,
                             String description, String visibility, String status, String lockStatus, String lockHash,
                             LocalDateTime lockUpdatedAt, LocalDateTime createdAt, LocalDateTime updatedAt,
                             ResolutionResult resolution) {
    }

    public record InstanceLockVO(String status, String hash, LocalDateTime updatedAt, ResolutionResult resolution) {
    }

    public record ConfigItemVO(String key, String label, String type, String value, String defaultValue,
                               boolean overridden, List<String> options, Double min, Double max, String description) {
    }

    public record LaunchPrecheckItem(String code, String level, String title, String detail) {
    }

    public record LaunchPrecheckReport(String status, boolean passed, List<LaunchPrecheckItem> items,
                                       LocalDateTime generatedAt) {
    }

    public record LaunchRecordVO(Long id, Long instanceId, Long userId, String manifestHash, String precheckStatus,
                                 LaunchPrecheckReport precheck, String commandText, Object manifest,
                                 LocalDateTime createdAt) {
    }
}
