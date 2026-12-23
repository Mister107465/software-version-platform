package com.example.versionplatform.distribution.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.versionplatform.common.BusinessException;
import com.example.versionplatform.distribution.dto.ConflictDtos.ConflictSaveRequest;
import com.example.versionplatform.distribution.dto.ConflictDtos.ConflictVO;
import com.example.versionplatform.distribution.entity.DepConflict;
import com.example.versionplatform.distribution.entity.DepPackage;
import com.example.versionplatform.distribution.mapper.DepConflictMapper;
import com.example.versionplatform.distribution.mapper.DepPackageMapper;
import com.example.versionplatform.distribution.resolver.VersionRange;
import com.example.versionplatform.system.service.AuditService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
public class ConflictService {

    private final DepConflictMapper conflictMapper;
    private final DepPackageMapper packageMapper;
    private final AuditService auditService;

    public List<ConflictVO> list() {
        List<ConflictVO> views = new ArrayList<>();
        for (DepConflict c : conflictMapper.selectList(new LambdaQueryWrapper<DepConflict>().orderByDesc(DepConflict::getId))) {
            views.add(toVO(c));
        }
        return views;
    }

    @Transactional
    public ConflictVO create(ConflictSaveRequest request) {
        validate(request, null);
        DepConflict conflict = new DepConflict();
        apply(conflict, request);
        conflict.setCreatedAt(LocalDateTime.now());
        conflictMapper.insert(conflict);
        auditService.record("dependency", "create-conflict", "dep-conflict", conflict.getId(),
                "新增不兼容规则 " + coord(request.packageAId()) + " × " + coord(request.packageBId()));
        return toVO(conflict);
    }

    @Transactional
    public ConflictVO update(Long id, ConflictSaveRequest request) {
        DepConflict conflict = require(id);
        validate(request, id);
        apply(conflict, request);
        conflictMapper.updateById(conflict);
        auditService.record("dependency", "update-conflict", "dep-conflict", id,
                "修改不兼容规则 " + coord(request.packageAId()) + " × " + coord(request.packageBId()));
        return toVO(conflict);
    }

    @Transactional
    public void delete(Long id) {
        DepConflict conflict = require(id);
        conflictMapper.deleteById(id);
        auditService.record("dependency", "delete-conflict", "dep-conflict", id, "删除不兼容规则 #" + id);
    }

    private void validate(ConflictSaveRequest request, Long excludeId) {
        if (request.packageAId().equals(request.packageBId())) {
            throw BusinessException.badRequest("不能把同一个依赖包配置为与自身冲突");
        }
        if (packageMapper.selectById(request.packageAId()) == null) {
            throw BusinessException.badRequest("依赖包 A 不存在");
        }
        if (packageMapper.selectById(request.packageBId()) == null) {
            throw BusinessException.badRequest("依赖包 B 不存在");
        }
        validateRange(request.versionRangeA(), "A");
        validateRange(request.versionRangeB(), "B");
        if (!StringUtils.hasText(request.reason())) {
            throw BusinessException.badRequest("请填写冲突原因，方便用户理解");
        }
        Long dup = conflictMapper.selectCount(new LambdaQueryWrapper<DepConflict>()
                .eq(DepConflict::getPackageAId, request.packageAId())
                .eq(DepConflict::getPackageBId, request.packageBId())
                .ne(excludeId != null, DepConflict::getId, excludeId));
        if (dup != null && dup > 0) {
            throw BusinessException.conflict("这两个依赖包之间已经存在一条不兼容规则，请编辑原规则");
        }
    }

    private void validateRange(String range, String which) {
        if (!StringUtils.hasText(range) || "*".equals(range.trim())) {
            return;
        }
        try {
            VersionRange.parse(range);
        } catch (IllegalArgumentException e) {
            throw BusinessException.badRequest("依赖包 " + which + " 的版本范围无效：" + e.getMessage());
        }
    }

    private void apply(DepConflict conflict, ConflictSaveRequest request) {
        conflict.setPackageAId(request.packageAId());
        conflict.setPackageBId(request.packageBId());
        conflict.setVersionRangeA(StringUtils.hasText(request.versionRangeA()) ? request.versionRangeA().trim() : null);
        conflict.setVersionRangeB(StringUtils.hasText(request.versionRangeB()) ? request.versionRangeB().trim() : null);
        conflict.setLevel(request.level());
        conflict.setReason(request.reason().trim());
        conflict.setEnabled(request.enabled() == null || request.enabled() ? 1 : 0);
    }

    private DepConflict require(Long id) {
        DepConflict conflict = conflictMapper.selectById(id);
        if (conflict == null) {
            throw BusinessException.notFound("不兼容规则不存在");
        }
        return conflict;
    }

    private ConflictVO toVO(DepConflict c) {
        return new ConflictVO(c.getId(), c.getPackageAId(), coord(c.getPackageAId()), c.getPackageBId(), coord(c.getPackageBId()),
                c.getVersionRangeA(), c.getVersionRangeB(), c.getLevel(), c.getReason(), Integer.valueOf(1).equals(c.getEnabled()));
    }

    private String coord(Long packageId) {
        DepPackage pkg = packageMapper.selectById(packageId);
        return pkg == null ? "#" + packageId : pkg.getNamespace() + ":" + pkg.getName();
    }
}

