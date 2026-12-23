package com.example.versionplatform.distribution.dto;

import com.example.versionplatform.distribution.entity.DepFile;
import com.example.versionplatform.distribution.entity.DepPackage;
import com.example.versionplatform.distribution.entity.DepVersion;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;

public final class DistributionDtos {

    private DistributionDtos() {
    }

    public record PackageSaveRequest(
            @NotBlank(message = "命名空间不能为空")
            @Pattern(regexp = "^[A-Za-z0-9][A-Za-z0-9._-]{0,63}$", message = "命名空间格式不正确")
            String namespace,
            @NotBlank(message = "依赖名不能为空")
            @Pattern(regexp = "^[A-Za-z0-9][A-Za-z0-9._-]{0,63}$", message = "依赖名格式不正确")
            String name,
            @Size(max = 128) String displayName,
            @Pattern(regexp = "LIB|PLUGIN|RUNTIME|ASSET", message = "分类只能是 LIB、PLUGIN、RUNTIME、ASSET") String category,
            @Size(max = 5000) String description,
            @Size(max = 512) String homepage,
            @Size(max = 128) String license,
            @Pattern(regexp = "ACTIVE|ARCHIVED", message = "状态只能是 ACTIVE 或 ARCHIVED") String status) {
    }

    public record DepVersionSaveRequest(
            @NotBlank(message = "依赖版本号不能为空")
            @Pattern(regexp = "^[0-9]+\\.[0-9]+\\.[0-9]+([-+][0-9A-Za-z.-]+)?$",
                    message = "依赖版本号需为语义化版本，如 1.2.0")
            String version,
            @Size(max = 20000, message = "版本说明过长") String releaseNotes) {
    }

    public record RelationRequest(
            @NotNull(message = "请选择目标依赖包") Long targetPackageId,
            Long targetVersionId,
            @Size(max = 128, message = "版本范围最多 128 个字符") String versionRange,
            Boolean required) {
    }

    public record DependencyViewVO(Long id, Long targetPackageId, String namespace, String packageName,
                                   String displayName, Long targetVersionId, String targetVersion,
                                   String versionRange, boolean required) {
    }

    public record PackageDetailVO(DepPackage pkg, List<DepVersion> versions) {
    }

    public record DepVersionDetailVO(DepVersion version, DepPackage pkg, List<DepFile> files,
                                     List<DependencyViewVO> dependencies, long downloadCount) {
    }
}

