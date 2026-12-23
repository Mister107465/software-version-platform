package com.example.versionplatform.instance.controller;

import com.example.versionplatform.common.ApiResponse;
import com.example.versionplatform.instance.dto.InstanceDtos.ConfigItemVO;
import com.example.versionplatform.instance.dto.InstanceDtos.InstanceCreateRequest;
import com.example.versionplatform.instance.dto.InstanceDtos.InstanceLockVO;
import com.example.versionplatform.instance.dto.InstanceDtos.InstanceUpdateRequest;
import com.example.versionplatform.instance.dto.InstanceDtos.InstanceVO;
import com.example.versionplatform.instance.dto.InstanceDtos.ManualDependencyRequest;
import com.example.versionplatform.instance.dto.InstanceDtos.VersionSwitchRequest;
import com.example.versionplatform.instance.entity.Instance;
import com.example.versionplatform.instance.service.InstanceConfigService;
import com.example.versionplatform.instance.service.InstanceService;
import com.example.versionplatform.security.SecurityUtil;
import com.example.versionplatform.system.service.AuditService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@Tag(name = "实例与配置")
@RestController
@RequestMapping("/api/v1/instances")
@RequiredArgsConstructor
public class InstanceController {

    private final InstanceService instanceService;
    private final InstanceConfigService configService;
    private final AuditService auditService;

    @Operation(summary = "我的实例列表")
    @GetMapping
    public ApiResponse<List<InstanceVO>> list() {
        return ApiResponse.ok(instanceService.listMine());
    }

    @Operation(summary = "创建实例（自动解析并锁定依赖）")
    @PostMapping
    public ApiResponse<InstanceVO> create(@Valid @RequestBody InstanceCreateRequest request) {
        return ApiResponse.ok(instanceService.create(request));
    }

    @Operation(summary = "实例详情（含当前锁定清单）")
    @GetMapping("/{id}")
    public ApiResponse<InstanceVO> detail(@PathVariable Long id) {
        return ApiResponse.ok(instanceService.getVO(id));
    }

    @Operation(summary = "编辑实例信息")
    @PutMapping("/{id}")
    public ApiResponse<InstanceVO> update(@PathVariable Long id, @Valid @RequestBody InstanceUpdateRequest request) {
        return ApiResponse.ok(instanceService.update(id, request));
    }

    @Operation(summary = "删除实例（软删除）")
    @DeleteMapping("/{id}")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        instanceService.delete(id);
        return ApiResponse.ok();
    }

    @Operation(summary = "复制实例（含依赖与配置覆盖）")
    @PostMapping("/{id}/copy")
    public ApiResponse<InstanceVO> copy(@PathVariable Long id) {
        return ApiResponse.ok(instanceService.copy(id));
    }

    @Operation(summary = "按当前选中版本与手动依赖重新解析并刷新锁定清单")
    @PostMapping("/{id}/resolve")
    public ApiResponse<InstanceVO> resolve(@PathVariable Long id) {
        return ApiResponse.ok(instanceService.refreshLock(id));
    }

    @Operation(summary = "查看锁定清单")
    @GetMapping("/{id}/lock")
    public ApiResponse<InstanceLockVO> lock(@PathVariable Long id) {
        return ApiResponse.ok(instanceService.getLock(id));
    }

    @Operation(summary = "切换实例版本并重新解析依赖")
    @PutMapping("/{id}/version")
    public ApiResponse<InstanceVO> switchVersion(@PathVariable Long id, @Valid @RequestBody VersionSwitchRequest request) {
        return ApiResponse.ok(instanceService.switchVersion(id, request.versionId()));
    }

    @Operation(summary = "手动添加/覆盖依赖选择并重新解析")
    @PostMapping("/{id}/dependencies")
    public ApiResponse<InstanceVO> addDependency(@PathVariable Long id, @Valid @RequestBody ManualDependencyRequest request) {
        return ApiResponse.ok(instanceService.addManualDependency(id, request));
    }

    @Operation(summary = "移除手动选择的依赖并重新解析")
    @DeleteMapping("/{id}/dependencies/{packageId}")
    public ApiResponse<InstanceVO> removeDependency(@PathVariable Long id, @PathVariable Long packageId) {
        return ApiResponse.ok(instanceService.removeManualDependency(id, packageId));
    }

    @Operation(summary = "读取实例配置（含默认值与覆盖标记）")
    @GetMapping("/{id}/config")
    public ApiResponse<List<ConfigItemVO>> getConfig(@PathVariable Long id) {
        instanceService.requireAccessible(id);
        return ApiResponse.ok(configService.listConfig(id));
    }

    @Operation(summary = "保存实例配置（类型、范围与联动校验）")
    @PutMapping("/{id}/config")
    public ApiResponse<List<ConfigItemVO>> saveConfig(@PathVariable Long id, @RequestBody Map<String, String> values) {
        instanceService.requireOwned(id);
        List<ConfigItemVO> result = configService.saveConfig(id, values, SecurityUtil.currentUserId());
        auditService.record("instance", "update-config", "instance", id, "更新实例配置项 " + (values == null ? 0 : values.keySet()));
        return ApiResponse.ok(result);
    }

    @Operation(summary = "恢复默认配置")
    @PostMapping("/{id}/config/reset")
    public ApiResponse<List<ConfigItemVO>> resetConfig(@PathVariable Long id) {
        instanceService.requireOwned(id);
        List<ConfigItemVO> result = configService.reset(id);
        auditService.record("instance", "reset-config", "instance", id, "恢复默认配置");
        return ApiResponse.ok(result);
    }
}
