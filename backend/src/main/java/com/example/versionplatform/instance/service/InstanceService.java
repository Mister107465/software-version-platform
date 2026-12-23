package com.example.versionplatform.instance.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.versionplatform.common.BusinessException;
import com.example.versionplatform.common.HashUtil;
import com.example.versionplatform.distribution.dto.ResolutionDtos.ManualSelection;
import com.example.versionplatform.distribution.dto.ResolutionDtos.ResolutionResult;
import com.example.versionplatform.distribution.dto.ResolutionDtos.ResolvedDependency;
import com.example.versionplatform.distribution.entity.DepVersion;
import com.example.versionplatform.distribution.mapper.DepVersionMapper;
import com.example.versionplatform.distribution.service.DependencyResolver;
import com.example.versionplatform.instance.dto.InstanceDtos.InstanceCreateRequest;
import com.example.versionplatform.instance.dto.InstanceDtos.InstanceLockVO;
import com.example.versionplatform.instance.dto.InstanceDtos.InstanceUpdateRequest;
import com.example.versionplatform.instance.dto.InstanceDtos.InstanceVO;
import com.example.versionplatform.instance.dto.InstanceDtos.ManualDependencyRequest;
import com.example.versionplatform.instance.entity.Instance;
import com.example.versionplatform.instance.entity.InstanceConfigItem;
import com.example.versionplatform.instance.entity.InstanceDependency;
import com.example.versionplatform.instance.entity.InstanceLock;
import com.example.versionplatform.instance.mapper.InstanceConfigItemMapper;
import com.example.versionplatform.instance.mapper.InstanceDependencyMapper;
import com.example.versionplatform.instance.mapper.InstanceLockMapper;
import com.example.versionplatform.instance.mapper.InstanceMapper;
import com.example.versionplatform.security.SecurityUtil;
import com.example.versionplatform.software.entity.AppSoftware;
import com.example.versionplatform.software.entity.SoftwareVersion;
import com.example.versionplatform.software.mapper.AppSoftwareMapper;
import com.example.versionplatform.software.mapper.SoftwareVersionMapper;
import com.example.versionplatform.system.service.AuditService;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class InstanceService {

    private static final List<String> USABLE_VERSION = List.of("RELEASED", "DEPRECATED");
    private static final List<String> USABLE_DEP = List.of("RELEASED", "DEPRECATED");

    private final InstanceMapper instanceMapper;
    private final InstanceDependencyMapper dependencyMapper;
    private final InstanceLockMapper lockMapper;
    private final InstanceConfigItemMapper configItemMapper;
    private final AppSoftwareMapper softwareMapper;
    private final SoftwareVersionMapper versionMapper;
    private final DepVersionMapper depVersionMapper;
    private final DependencyResolver dependencyResolver;
    private final ObjectMapper objectMapper;
    private final AuditService auditService;

    // ------------------------------------------------------------------ 查询

    public List<InstanceVO> listMine() {
        Long uid = SecurityUtil.currentUserId();
        List<Instance> list = instanceMapper.selectList(new LambdaQueryWrapper<Instance>()
                .eq(Instance::getOwnerId, uid).eq(Instance::getDeleted, 0)
                .orderByDesc(Instance::getUpdatedAt).orderByDesc(Instance::getId));
        List<InstanceVO> result = new ArrayList<>();
        for (Instance instance : list) {
            result.add(toVO(instance));
        }
        return result;
    }

    public InstanceVO getVO(Long instanceId) {
        return toVO(requireAccessible(instanceId));
    }

    public InstanceLockVO getLock(Long instanceId) {
        Instance instance = requireAccessible(instanceId);
        InstanceLock lock = lockMapper.selectOne(new LambdaQueryWrapper<InstanceLock>().eq(InstanceLock::getInstanceId, instanceId));
        if (lock == null) {
            return new InstanceLockVO("MISSING", null, null, null);
        }
        return new InstanceLockVO(effectiveLockStatus(instance, lock), lock.getManifestHash(), lock.getCreatedAt(),
                parseManifest(lock.getManifestJson()));
    }

    public Instance requireAccessible(Long instanceId) {
        Instance instance = requireExisting(instanceId);
        Long uid = SecurityUtil.currentUserId();
        if (!Objects.equals(uid, instance.getOwnerId()) && !SecurityUtil.isAdmin()
                && !"PUBLIC".equals(instance.getVisibility())) {
            throw BusinessException.forbidden("无权访问该实例");
        }
        return instance;
    }

    public Instance requireOwned(Long instanceId) {
        Instance instance = requireExisting(instanceId);
        Long uid = SecurityUtil.currentUserId();
        if (!Objects.equals(uid, instance.getOwnerId()) && !SecurityUtil.isAdmin()) {
            throw BusinessException.forbidden("无权操作该实例");
        }
        return instance;
    }

    /**
     * 日志等私密内容仅实例所有者或管理员可读（公开实例的日志也不对外公开）。
     */
    public Instance requireOwnedRead(Long instanceId) {
        Instance instance = requireExisting(instanceId);
        Long uid = SecurityUtil.currentUserId();
        if (!Objects.equals(uid, instance.getOwnerId()) && !SecurityUtil.isAdmin()) {
            throw BusinessException.forbidden("无权查看该实例的日志");
        }
        return instance;
    }

    private Instance requireExisting(Long instanceId) {
        Instance instance = instanceMapper.selectById(instanceId);
        if (instance == null || Integer.valueOf(1).equals(instance.getDeleted())) {
            throw BusinessException.notFound("实例不存在或已删除");
        }
        return instance;
    }

    public InstanceVO toVO(Instance instance) {
        AppSoftware software = softwareMapper.selectById(instance.getSoftwareId());
        SoftwareVersion version = versionMapper.selectById(instance.getVersionId());
        InstanceLock lock = lockMapper.selectOne(new LambdaQueryWrapper<InstanceLock>().eq(InstanceLock::getInstanceId, instance.getId()));
        ResolutionResult resolution = lock == null ? null : parseManifest(lock.getManifestJson());
        return new InstanceVO(instance.getId(), instance.getOwnerId(), instance.getName(), instance.getSoftwareId(),
                software == null ? null : software.getName(), software == null ? null : software.getCode(),
                instance.getVersionId(), version == null ? null : version.getVersionNo(),
                version == null ? null : version.getChannel(), version == null ? null : version.getStatus(),
                instance.getDescription(), instance.getVisibility(), instance.getStatus(),
                lock == null ? "MISSING" : effectiveLockStatus(instance, lock),
                lock == null ? null : lock.getManifestHash(), lock == null ? null : lock.getCreatedAt(),
                instance.getCreatedAt(), instance.getUpdatedAt(), resolution);
    }

    private String effectiveLockStatus(Instance instance, InstanceLock lock) {
        if ("OUTDATED".equals(lock.getStatus())) {
            return "OUTDATED";
        }
        if (!Objects.equals(lock.getVersionId(), instance.getVersionId())) {
            return "OUTDATED";
        }
        SoftwareVersion root = versionMapper.selectById(instance.getVersionId());
        if (root == null || !USABLE_VERSION.contains(root.getStatus())) {
            return "OUTDATED";
        }
        ResolutionResult resolution = parseManifest(lock.getManifestJson());
        if (resolution == null || !resolution.success()) {
            return "OUTDATED";
        }
        if (!staleCheck(resolution).isEmpty()) {
            return "OUTDATED";
        }
        return "VALID";
    }

    // ------------------------------------------------------------------ 创建/编辑/删除/复制

    @Transactional
    public InstanceVO create(InstanceCreateRequest request) {
        Long uid = SecurityUtil.currentUserId();
        String name = request.name().trim();
        ensureNameUnique(uid, name, null);
        SoftwareVersion version = versionMapper.selectById(request.versionId());
        if (version == null || !version.getSoftwareId().equals(request.softwareId())) {
            throw BusinessException.badRequest("所选软件版本不存在或不属于该软件");
        }
        if (!USABLE_VERSION.contains(version.getStatus())) {
            throw BusinessException.badRequest("只能选择已发布或已弃用的版本创建实例（当前状态：" + version.getStatus() + "）");
        }
        ResolutionResult result = dependencyResolver.resolve(version.getId(), List.of());
        if (!result.success()) {
            throw BusinessException.conflict("依赖解析失败，无法创建实例", result);
        }
        LocalDateTime now = LocalDateTime.now();
        Instance instance = new Instance();
        instance.setOwnerId(uid);
        instance.setName(name);
        instance.setSoftwareId(request.softwareId());
        instance.setVersionId(request.versionId());
        instance.setDescription(StringUtils.hasText(request.description()) ? request.description().trim() : null);
        instance.setVisibility(StringUtils.hasText(request.visibility()) ? request.visibility() : "PRIVATE");
        instance.setStatus("ACTIVE");
        instance.setCreatedAt(now);
        instance.setUpdatedAt(now);
        instance.setDeleted(0);
        instanceMapper.insert(instance);
        applyResolution(instance, result, new LinkedHashMap<>());
        auditService.record("instance", "create", "instance", instance.getId(),
                "创建实例 " + name + "，版本 " + version.getVersionNo() + "，锁定依赖 " + result.resolved().size() + " 个");
        return toVO(instance);
    }

    @Transactional
    public InstanceVO update(Long instanceId, InstanceUpdateRequest request) {
        Instance instance = requireOwned(instanceId);
        String name = request.name().trim();
        ensureNameUnique(instance.getOwnerId(), name, instanceId);
        instance.setName(name);
        instance.setDescription(StringUtils.hasText(request.description()) ? request.description().trim() : null);
        if (StringUtils.hasText(request.visibility())) {
            instance.setVisibility(request.visibility());
        }
        instance.setUpdatedAt(LocalDateTime.now());
        instanceMapper.updateById(instance);
        auditService.record("instance", "update", "instance", instanceId, "编辑实例信息 " + name);
        return toVO(instance);
    }

    @Transactional
    public void delete(Long instanceId) {
        Instance instance = requireOwned(instanceId);
        instance.setDeleted(1);
        instance.setUpdatedAt(LocalDateTime.now());
        instanceMapper.updateById(instance);
        auditService.record("instance", "delete", "instance", instanceId, "删除实例 " + instance.getName());
    }

    @Transactional
    public InstanceVO copy(Long instanceId) {
        Instance source = requireOwned(instanceId);
        Long uid = SecurityUtil.currentUserId();
        String base = source.getName() + "-副本";
        String name = base;
        int suffix = 2;
        while (instanceMapper.selectCount(new LambdaQueryWrapper<Instance>()
                .eq(Instance::getOwnerId, uid).eq(Instance::getDeleted, 0).eq(Instance::getName, name)) > 0) {
            name = base + suffix++;
        }
        Map<Long, Long> manual = manualMap(instanceId);
        List<ManualSelection> selections = manual.entrySet().stream()
                .map(e -> new ManualSelection(e.getKey(), e.getValue())).toList();
        ResolutionResult result = dependencyResolver.resolve(source.getVersionId(), selections);
        if (!result.success()) {
            throw BusinessException.conflict("源实例依赖解析失败，无法复制", result);
        }
        LocalDateTime now = LocalDateTime.now();
        Instance copy = new Instance();
        copy.setOwnerId(uid);
        copy.setName(name);
        copy.setSoftwareId(source.getSoftwareId());
        copy.setVersionId(source.getVersionId());
        copy.setDescription(source.getDescription());
        copy.setVisibility("PRIVATE");
        copy.setStatus("ACTIVE");
        copy.setCreatedAt(now);
        copy.setUpdatedAt(now);
        copy.setDeleted(0);
        instanceMapper.insert(copy);
        applyResolution(copy, result, manual);
        // 复制配置覆盖项
        for (InstanceConfigItem item : configItemMapper.selectList(new LambdaQueryWrapper<InstanceConfigItem>()
                .eq(InstanceConfigItem::getInstanceId, instanceId))) {
            InstanceConfigItem cloned = new InstanceConfigItem();
            cloned.setInstanceId(copy.getId());
            cloned.setConfigKey(item.getConfigKey());
            cloned.setConfigValue(item.getConfigValue());
            cloned.setValueType(item.getValueType());
            cloned.setUpdatedBy(uid);
            cloned.setUpdatedAt(now);
            configItemMapper.insert(cloned);
        }
        auditService.record("instance", "copy", "instance", copy.getId(), "从实例 #" + instanceId + " 复制为 " + name);
        return toVO(copy);
    }

    // ------------------------------------------------------------------ 依赖锁定

    @Transactional
    public InstanceVO refreshLock(Long instanceId) {
        Instance instance = requireOwned(instanceId);
        ResolutionResult result = resolveOrFail(instance, manualMap(instanceId));
        applyResolution(instance, result, manualMap(instanceId));
        touch(instance);
        auditService.record("instance", "resolve-dependencies", "instance", instanceId,
                "重新解析依赖，锁定 " + result.resolved().size() + " 个依赖");
        return toVO(instance);
    }

    @Transactional
    public InstanceVO switchVersion(Long instanceId, Long targetVersionId) {
        Instance instance = requireOwned(instanceId);
        SoftwareVersion target = versionMapper.selectById(targetVersionId);
        if (target == null || !target.getSoftwareId().equals(instance.getSoftwareId())) {
            throw BusinessException.badRequest("目标版本不存在或不属于同一软件，实例不能跨软件切换版本");
        }
        if (!USABLE_VERSION.contains(target.getStatus())) {
            throw BusinessException.badRequest("目标版本当前不可用于实例（状态：" + target.getStatus() + "）");
        }
        String oldVersion = requireVersionNo(instance.getVersionId());
        Map<Long, Long> manual = manualMap(instanceId);
        ResolutionResult result = resolveOrFail(instance, targetVersionId, manual);
        instance.setVersionId(targetVersionId);
        applyResolution(instance, result, manual);
        touch(instance);
        auditService.record("instance", "switch-version", "instance", instanceId,
                "实例切换版本 v" + oldVersion + " → v" + target.getVersionNo() + "，重新锁定依赖 " + result.resolved().size() + " 个");
        return toVO(instance);
    }

    @Transactional
    public InstanceVO addManualDependency(Long instanceId, ManualDependencyRequest request) {
        Instance instance = requireOwned(instanceId);
        Map<Long, Long> manual = manualMap(instanceId);
        Map<Long, Long> next = new LinkedHashMap<>(manual);
        next.put(request.packageId(), request.versionId());
        ResolutionResult result = resolveOrFail(instance, next);
        applyResolution(instance, result, next);
        touch(instance);
        auditService.record("instance", "add-dependency", "instance", instanceId,
                "手动选择依赖包 #" + request.packageId() + " → 版本 #" + request.versionId());
        return toVO(instance);
    }

    @Transactional
    public InstanceVO removeManualDependency(Long instanceId, Long packageId) {
        Instance instance = requireOwned(instanceId);
        Map<Long, Long> manual = new LinkedHashMap<>(manualMap(instanceId));
        if (!manual.containsKey(packageId)) {
            throw BusinessException.badRequest("该依赖不是手动添加的，自动解析出的依赖请通过切换版本或调整声明来改变");
        }
        manual.remove(packageId);
        ResolutionResult result = resolveOrFail(instance, manual);
        applyResolution(instance, result, manual);
        touch(instance);
        auditService.record("instance", "remove-dependency", "instance", instanceId,
                "移除手动选择的依赖包 #" + packageId);
        return toVO(instance);
    }

    private Map<Long, Long> manualMap(Long instanceId) {
        Map<Long, Long> map = new LinkedHashMap<>();
        for (InstanceDependency dep : dependencyMapper.selectList(new LambdaQueryWrapper<InstanceDependency>()
                .eq(InstanceDependency::getInstanceId, instanceId)
                .eq(InstanceDependency::getSource, "MANUAL")
                .eq(InstanceDependency::getEnabled, 1)
                .orderByAsc(InstanceDependency::getId))) {
            map.put(dep.getPackageId(), dep.getDepVersionId());
        }
        return map;
    }

    private ResolutionResult resolveOrFail(Instance instance, Map<Long, Long> manual) {
        return resolveOrFail(instance, instance.getVersionId(), manual);
    }

    private ResolutionResult resolveOrFail(Instance instance, Long versionId, Map<Long, Long> manual) {
        List<ManualSelection> selections = manual.entrySet().stream()
                .map(e -> new ManualSelection(e.getKey(), e.getValue())).toList();
        ResolutionResult result = dependencyResolver.resolve(versionId, selections);
        if (!result.success()) {
            throw BusinessException.conflict("依赖解析失败，请根据冲突信息调整后重试", result);
        }
        return result;
    }

    private void applyResolution(Instance instance, ResolutionResult result, Map<Long, Long> manual) {
        LocalDateTime now = LocalDateTime.now();
        String json;
        try {
            json = objectMapper.writeValueAsString(result);
        } catch (Exception e) {
            throw new IllegalStateException("序列化锁定清单失败", e);
        }
        String hash = HashUtil.sha256(json);
        InstanceLock lock = lockMapper.selectOne(new LambdaQueryWrapper<InstanceLock>()
                .eq(InstanceLock::getInstanceId, instance.getId()));
        if (lock == null) {
            lock = new InstanceLock();
            lock.setInstanceId(instance.getId());
            lock.setVersionId(instance.getVersionId());
            lock.setManifestJson(json);
            lock.setManifestHash(hash);
            lock.setStatus("VALID");
            lock.setCreatedAt(now);
            lockMapper.insert(lock);
        } else {
            lock.setVersionId(instance.getVersionId());
            lock.setManifestJson(json);
            lock.setManifestHash(hash);
            lock.setStatus("VALID");
            lock.setCreatedAt(now);
            lockMapper.updateById(lock);
        }
        dependencyMapper.delete(new LambdaQueryWrapper<InstanceDependency>()
                .eq(InstanceDependency::getInstanceId, instance.getId()));
        for (Map.Entry<Long, Long> entry : manual.entrySet()) {
            insertDependency(instance.getId(), entry.getKey(), entry.getValue(), "MANUAL", now);
        }
        for (ResolvedDependency dep : result.resolved()) {
            if (!dep.manual()) {
                insertDependency(instance.getId(), dep.packageId(), dep.versionId(), "AUTO", now);
            }
        }
    }

    private void insertDependency(Long instanceId, Long packageId, Long depVersionId, String source, LocalDateTime now) {
        InstanceDependency dep = new InstanceDependency();
        dep.setInstanceId(instanceId);
        dep.setPackageId(packageId);
        dep.setDepVersionId(depVersionId);
        dep.setSource(source);
        dep.setEnabled(1);
        dep.setCreatedAt(now);
        dependencyMapper.insert(dep);
    }

    private ResolutionResult parseManifest(String json) {
        if (!StringUtils.hasText(json)) {
            return null;
        }
        try {
            return objectMapper.readValue(json, ResolutionResult.class);
        } catch (Exception e) {
            return null;
        }
    }

    private List<ResolvedDependency> staleCheck(ResolutionResult resolution) {
        List<ResolvedDependency> notUsable = new ArrayList<>();
        if (resolution == null) {
            return notUsable;
        }
        for (ResolvedDependency dep : resolution.resolved()) {
            DepVersion dv = depVersionMapper.selectById(dep.versionId());
            if (dv == null || !USABLE_DEP.contains(dv.getStatus())) {
                notUsable.add(dep);
            }
        }
        return notUsable;
    }

    private void ensureNameUnique(Long ownerId, String name, Long excludeId) {
        LambdaQueryWrapper<Instance> wrapper = new LambdaQueryWrapper<Instance>()
                .eq(Instance::getOwnerId, ownerId).eq(Instance::getDeleted, 0).eq(Instance::getName, name);
        if (excludeId != null) {
            wrapper.ne(Instance::getId, excludeId);
        }
        Long count = instanceMapper.selectCount(wrapper);
        if (count != null && count > 0) {
            throw BusinessException.conflict("你已有一个同名实例「" + name + "」，请换一个名称");
        }
    }

    private String requireVersionNo(Long versionId) {
        SoftwareVersion version = versionMapper.selectById(versionId);
        return version == null ? "#" + versionId : version.getVersionNo();
    }

    private void touch(Instance instance) {
        instance.setUpdatedAt(LocalDateTime.now());
        instanceMapper.updateById(instance);
    }
}
