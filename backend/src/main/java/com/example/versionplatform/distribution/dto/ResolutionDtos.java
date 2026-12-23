package com.example.versionplatform.distribution.dto;

import jakarta.validation.constraints.NotNull;

import java.util.List;

public final class ResolutionDtos {

    private ResolutionDtos() {
    }

    public record ManualSelection(@NotNull(message = "请选择依赖包") Long packageId,
                                  @NotNull(message = "请选择依赖版本") Long versionId) {
    }

    public record ResolvePreviewRequest(@NotNull(message = "请选择软件版本") Long versionId,
                                        List<ManualSelection> manualDependencies) {
    }

    public record ResolvedDependency(Long packageId, String namespace, String packageName, String displayName,
                                     Long versionId, String version, Long fileId, String fileName, Long fileSize,
                                     String sha256, boolean manual, boolean direct) {
    }

    public record OptionalSuggestion(Long packageId, String namespace, String packageName, String displayName,
                                     Long versionId, String version, String versionRange, String requiredBy) {
    }

    public record ResolutionIssue(String code, String level, String message, String packageCoordinate) {
    }

    public record ConstraintTrace(String packageCoordinate, List<String> constraints) {
    }

    public record ResolutionResult(boolean success, Long versionId, List<ResolvedDependency> resolved,
                                   List<OptionalSuggestion> suggestions, List<ResolutionIssue> issues,
                                   List<ConstraintTrace> constraintTrace) {
    }
}

