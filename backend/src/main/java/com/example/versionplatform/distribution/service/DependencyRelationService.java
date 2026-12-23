package com.example.versionplatform.distribution.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.versionplatform.common.BusinessException;
import com.example.versionplatform.distribution.dto.DistributionDtos.DependencyViewVO;
import com.example.versionplatform.distribution.dto.DistributionDtos.RelationRequest;
import com.example.versionplatform.distribution.entity.DepPackage;
import com.example.versionplatform.distribution.entity.DepVersion;
import com.example.versionplatform.distribution.entity.DependencyRelation;
import com.example.versionplatform.distribution.mapper.DepPackageMapper;
import com.example.versionplatform.distribution.mapper.DepVersionMapper;
import com.example.versionplatform.distribution.mapper.DependencyRelationMapper;
import com.example.versionplatform.distribution.resolver.VersionRange;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class DependencyRelationService {

    public static final String OWNER_VERSION = "VERSION";
    public static final String OWNER_DEP_VERSION = "DEP_VERSION";

    private final DependencyRelationMapper relationMapper;
    private final DepPackageMapper packageMapper;
    private final DepVersionMapper depVersionMapper;

    public List<DependencyRelation> listRaw(String ownerType, Long ownerId) {
        return relationMapper.selectList(new LambdaQueryWrapper<DependencyRelation>()
                .eq(DependencyRelation::getOwnerType, ownerType)
                .eq(DependencyRelation::getOwnerId, ownerId)
                .orderByAsc(DependencyRelation::getId));
    }

    public List<DependencyViewVO> listViews(String ownerType, Long ownerId) {
        List<DependencyRelation> relations = listRaw(ownerType, ownerId);
        List<DependencyViewVO> views = new ArrayList<>();
        for (DependencyRelation relation : relations) {
            DepPackage pkg = packageMapper.selectById(relation.getTargetPackageId());
            if (pkg == null) {
                continue;
            }
            String targetVersion = null;
            if (relation.getTargetVersionId() != null) {
                DepVersion dv = depVersionMapper.selectById(relation.getTargetVersionId());
                targetVersion = dv == null ? null : dv.getVersion();
            }
            views.add(new DependencyViewVO(relation.getId(), pkg.getId(), pkg.getNamespace(), pkg.getName(),
                    pkg.getDisplayName(), relation.getTargetVersionId(), targetVersion,
                    relation.getVersionRange(), Integer.valueOf(1).equals(relation.getIsRequired())));
        }
        return views;
    }

    /**
     * 整体替换某个版本/依赖版本的依赖声明。
     */
    public void replaceRelations(String ownerType, Long ownerId, List<RelationRequest> requests) {
        List<DependencyRelation> toInsert = new ArrayList<>();
        LocalDateTime now = LocalDateTime.now();
        Set<Long> seenPackages = new HashSet<>();
        if (requests != null) {
            for (RelationRequest req : requests) {
                if (req.targetPackageId() == null) {
                    throw BusinessException.badRequest("请选择目标依赖包");
                }
                if (!seenPackages.add(req.targetPackageId())) {
                    throw BusinessException.badRequest("同一个依赖包只能声明一条约束，请合并版本范围");
                }
                DepPackage pkg = packageMapper.selectById(req.targetPackageId());
                if (pkg == null) {
                    throw BusinessException.badRequest("目标依赖包不存在: #" + req.targetPackageId());
                }
                String range = StringUtils.hasText(req.versionRange()) ? req.versionRange().trim() : null;
                Long targetVersionId = req.targetVersionId();
                if (targetVersionId != null) {
                    DepVersion dv = depVersionMapper.selectById(targetVersionId);
                    if (dv == null || !dv.getPackageId().equals(pkg.getId())) {
                        throw BusinessException.badRequest("目标依赖版本不属于所选依赖包: " + pkg.getNamespace() + ":" + pkg.getName());
                    }
                } else {
                    if (!StringUtils.hasText(range)) {
                        throw BusinessException.badRequest("依赖 " + pkg.getNamespace() + ":" + pkg.getName() + " 需要指定版本或版本范围");
                    }
                    try {
                        VersionRange.parse(range);
                    } catch (IllegalArgumentException e) {
                        throw BusinessException.badRequest("依赖 " + pkg.getNamespace() + ":" + pkg.getName() + " 的版本范围无效：" + e.getMessage());
                    }
                }
                DependencyRelation relation = new DependencyRelation();
                relation.setOwnerType(ownerType);
                relation.setOwnerId(ownerId);
                relation.setTargetPackageId(pkg.getId());
                relation.setTargetVersionId(targetVersionId);
                relation.setVersionRange(range);
                relation.setIsRequired(req.required() == null || req.required() ? 1 : 0);
                relation.setCreatedAt(now);
                toInsert.add(relation);
            }
        }
        relationMapper.delete(new LambdaQueryWrapper<DependencyRelation>()
                .eq(DependencyRelation::getOwnerType, ownerType).eq(DependencyRelation::getOwnerId, ownerId));
        for (DependencyRelation relation : toInsert) {
            relationMapper.insert(relation);
        }
    }
}
