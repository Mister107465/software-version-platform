package com.example.versionplatform.distribution.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public final class ConflictDtos {

    private ConflictDtos() {
    }

    public record ConflictSaveRequest(
            @NotNull(message = "请选择依赖包 A") Long packageAId,
            @NotNull(message = "请选择依赖包 B") Long packageBId,
            @Size(max = 128) String versionRangeA,
            @Size(max = 128) String versionRangeB,
            @NotBlank(message = "请选择冲突级别")
            @Pattern(regexp = "ERROR|WARN", message = "冲突级别只能是 ERROR 或 WARN")
            String level,
            @Size(max = 500, message = "原因最多 500 个字符") String reason,
            Boolean enabled) {
    }

    public record ConflictVO(Long id, Long packageAId, String coordinateA, Long packageBId, String coordinateB,
                             String versionRangeA, String versionRangeB, String level, String reason,
                             boolean enabled) {
    }
}
