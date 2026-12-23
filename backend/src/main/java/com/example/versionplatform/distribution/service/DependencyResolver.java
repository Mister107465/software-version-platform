package com.example.versionplatform.distribution.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.versionplatform.distribution.dto.ResolutionDtos.ConstraintTrace;
import com.example.versionplatform.distribution.dto.ResolutionDtos.ManualSelection;
import com.example.versionplatform.distribution.dto.ResolutionDtos.OptionalSuggestion;
import com.example.versionplatform.distribution.dto.ResolutionDtos.ResolutionIssue;
import com.example.versionplatform.distribution.dto.ResolutionDtos.ResolutionResult;
import com.example.versionplatform.distribution.dto.ResolutionDtos.ResolvedDependency;
import com.example.versionplatform.distribution.entity.DepConflict;
import com.example.versionplatform.distribution.entity.DepFile;
import com.example.versionplatform.distribution.entity.DepPackage;
import com.example.versionplatform.distribution.entity.DepVersion;
import com.example.versionplatform.distribution.entity.DependencyRelation;
import com.example.versionplatform.distribution.mapper.DepConflictMapper;
import com.example.versionplatform.distribution.mapper.DepFileMapper;
import com.example.versionplatform.distribution.mapper.DepPackageMapper;
import com.example.versionplatform.distribution.mapper.DepVersionMapper;
import com.example.versionplatform.distribution.mapper.DependencyRelationMapper;
import com.example.versionplatform.distribution.resolver.SemVer;
import com.example.versionplatform.distribution.resolver.VersionRange;
import com.example.versionplatform.software.entity.SoftwareVersion;
import com.example.versionplatform.software.mapper.SoftwareVersionMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 依赖解析器：贪心选择满足全部约束的最高已发布版本，迭代展开传递依赖，检测冲突与环。
 * 约束子集见 {@link VersionRange}。
 */
@Service
@RequiredArgsConstructor
public class DependencyResolver {

    private static final int MAX_ITERATIONS = 50;
    private static final Set<String> RESOLVABLE_STATUS = Set.of("RELEASED", "DEPRECATED");

    private final SoftwareVersionMapper versionMapper;
    private final DepPackageMapper packageMapper;
    private final DepVersionMapper depVersionMapper;
    private final DepFileMapper depFileMapper;
    private final DepConflictMapper conflictMapper;
    private final DependencyRelationMapper relationMapper;

    private record Constraint(Long pinnedVersionId, VersionRange range, String origin, boolean manual) {
        boolean matches(DepVersion candidate) {
            if (pinnedVersionId != null && !pinnedVersionId.equals(candidate.getId())) {
                return false;
            }
            if (range != null) {
                try {
                    return range.matches(SemVer.parse(candidate.getVersion()));
                } catch (IllegalArgumentException e) {
                    return false;
                }
            }
            return true;
        }

        String describe() {
            String text;
            if (pinnedVersionId != null && range != null) {
                text = "=指定版本 且 " + range.getExpression();
            } else if (pinnedVersionId != null) {
                text = "=指定版本";
            } else {
                text = range.getExpression();
            }
            return text + "（" + origin + "）";
        }
    }

    public ResolutionResult resolve(Long rootVersionId, List<ManualSelection> manualSelections) {
        List<ResolutionIssue> issues = new ArrayList<>();
        List<ManualSelection> manuals = manualSelections == null ? List.of() : manualSelections;
        Map<Long, List<Constraint>> seed = new LinkedHashMap<>();

        SoftwareVersion root = rootVersionId == null ? null : versionMapper.selectById(rootVersionId);
        if (root == null) {
            issues.add(new ResolutionIssue("ROOT_NOT_FOUND", "ERROR", "软件版本不存在，无法解析依赖", null));
            return fail(rootVersionId, issues, Map.of());
        }
        if (!RESOLVABLE_STATUS.contains(root.getStatus())) {
            issues.add(new ResolutionIssue("ROOT_UNAVAILABLE", "ERROR",
                    "软件版本 v" + root.getVersionNo() + " 当前状态为 " + root.getStatus() + "，仅已发布或已弃用版本可参与解析", null));
            return fail(rootVersionId, issues, Map.of());
        }
        if ("DEPRECATED".equals(root.getStatus())) {
            issues.add(new ResolutionIssue("ROOT_DEPRECATED", "WARN",
                    "软件版本 v" + root.getVersionNo() + " 已弃用，仍可解析但建议升级到新版本", null));
        }

        String rootOrigin = "软件版本 v" + root.getVersionNo();
        given:
        for (DependencyRelation rel : relations("VERSION", rootVersionId)) {
            if (!Integer.valueOf(1).equals(rel.getIsRequired())) {
                continue;
            }
            Constraint c = toConstraint(rel, rootOrigin, false, issues);
            if (c != null) {
                seed.computeIfAbsent(rel.getTargetPackageId(), k -> new ArrayList<>()).add(c);
            } else if (Integer.valueOf(1).equals(rel.getIsRequired())) {
                break given;
            }
        }
        // 若根依赖声明本身存在无效范围/不存在包，直接失败
        if (issues.stream().anyMatch(i -> "ERROR".equals(i.level()))) {
            return fail(rootVersionId, issues, trace(seed));
        }

        Set<Long> manualPackages = new LinkedHashSet<>();
        for (ManualSelection manual : manuals) {
            if (manual == null || manual.packageId() == null || manual.versionId() == null) {
                issues.add(new ResolutionIssue("MANUAL_INVALID", "ERROR", "手动选择缺少依赖包或版本", null));
                continue;
            }
            DepPackage pkg = packageMapper.selectById(manual.packageId());
            DepVersion dv = depVersionMapper.selectById(manual.versionId());
            if (pkg == null) {
                issues.add(new ResolutionIssue("PACKAGE_NOT_FOUND", "ERROR", "手动选择的依赖包 #" + manual.packageId() + " 不存在", null));
                continue;
            }
            String coord = coord(pkg);
            if (dv == null || !dv.getPackageId().equals(pkg.getId())) {
                issues.add(new ResolutionIssue("MANUAL_INVALID", "ERROR", "手动选择的版本不属于依赖包 " + coord, coord));
                continue;
            }
            if (!RESOLVABLE_STATUS.contains(dv.getStatus())) {
                issues.add(new ResolutionIssue("MANUAL_UNAVAILABLE", "ERROR",
                        "手动选择的依赖 " + coord + " v" + dv.getVersion() + " 当前状态为 " + dv.getStatus() + "，不可使用", coord));
                continue;
            }
            manualPackages.add(pkg.getId());
            seed.computeIfAbsent(pkg.getId(), k -> new ArrayList<>())
                    .add(new Constraint(dv.getId(), null, "手动选择 v" + dv.getVersion(), true));
        }
        if (issues.stream().anyMatch(i -> "ERROR".equals(i.level()))) {
            return fail(rootVersionId, issues, trace(seed));
        }

        Map<Long, DepVersion> chosen = new LinkedHashMap<>();
        Map<Long, List<Constraint>> finalConstraints = new LinkedHashMap<>(seed);
        Set<String> seenStates = new HashSet<>();
        boolean converged = false;
        for (int iter = 0; iter < MAX_ITERATIONS; iter++) {
            Map<Long, List<Constraint>> constraints = new LinkedHashMap<>();
            seed.forEach((k, v) -> constraints.put(k, new ArrayList<>(v)));
            for (DepVersion dv : chosen.values()) {
                String origin = coordOfDepVersion(dv) + "@" + dv.getVersion();
                for (DependencyRelation rel : relations("DEP_VERSION", dv.getId())) {
                    if (!Integer.valueOf(1).equals(rel.getIsRequired())) {
                        continue;
                    }
                    Constraint c = toConstraint(rel, origin, false, issues);
                    if (c != null) {
                        constraints.computeIfAbsent(rel.getTargetPackageId(), k -> new ArrayList<>()).add(c);
                    }
                }
            }
            if (issues.stream().anyMatch(i -> "ERROR".equals(i.level()))) {
                return fail(rootVersionId, issues, trace(constraints));
            }
            Map<Long, DepVersion> next = new LinkedHashMap<>();
            for (Map.Entry<Long, List<Constraint>> entry : constraints.entrySet()) {
                Long pkgId = entry.getKey();
                List<Constraint> cs = entry.getValue();
                DepPackage pkg = packageMapper.selectById(pkgId);
                if (pkg == null) {
                    issues.add(new ResolutionIssue("PACKAGE_NOT_FOUND", "ERROR", "依赖包 #" + pkgId + " 不存在", "#" + pkgId));
                    continue;
                }
                List<DepVersion> candidates = new ArrayList<>(depVersionMapper.selectList(new LambdaQueryWrapper<DepVersion>()
                        .eq(DepVersion::getPackageId, pkgId).eq(DepVersion::getStatus, "RELEASED")));
                // 手动/固定指定到已弃用版本时仍作为候选，但后面会给出弃用告警
                for (Constraint c : cs) {
                    if (c.pinnedVersionId() != null) {
                        DepVersion pinned = depVersionMapper.selectById(c.pinnedVersionId());
                        if (pinned != null && pinned.getPackageId().equals(pkgId)
                                && RESOLVABLE_STATUS.contains(pinned.getStatus())
                                && candidates.stream().noneMatch(v -> v.getId().equals(pinned.getId()))) {
                            candidates.add(pinned);
                        }
                    }
                }
                List<DepVersion> satisfying = candidates.stream().filter(v -> cs.stream().allMatch(c -> c.matches(v))).toList();
                if (satisfying.isEmpty()) {
                    issues.add(new ResolutionIssue("NO_SOLUTION", "ERROR", noSolutionMessage(pkg, cs, candidates), coord(pkg)));
                    continue;
                }
                DepVersion best = satisfying.stream()
                        .max(Comparator.comparing((DepVersion v) -> safeSemVer(v.getVersion())).thenComparing(DepVersion::getId))
                        .orElseThrow();
                next.put(pkgId, best);
            }
            finalConstraints = constraints;
            if (issues.stream().anyMatch(i -> "ERROR".equals(i.level()))) {
                return fail(rootVersionId, issues, trace(finalConstraints));
            }
            String state = next.entrySet().stream().map(e -> e.getKey() + "=" + e.getValue().getId()).collect(Collectors.joining(","));
            if (state.equals(chosen.entrySet().stream().map(e -> e.getKey() + "=" + e.getValue().getId()).collect(Collectors.joining(",")))) {
                chosen = next;
                converged = true;
                break;
            }
            if (!seenStates.add(state)) {
                issues.add(new ResolutionIssue("RESOLUTION_UNSTABLE", "ERROR", "版本约束在迭代中来回震荡，无法收敛，请调整版本范围", null));
                return fail(rootVersionId, issues, trace(finalConstraints));
            }
            chosen = next;
        }
        if (!converged) {
            issues.add(new ResolutionIssue("RESOLUTION_UNSTABLE", "ERROR", "依赖解析超过最大迭代次数仍未收敛，请检查依赖关系", null));
            return fail(rootVersionId, issues, trace(finalConstraints));
        }

        // 拓扑排序（依赖在前），同时检测循环依赖
        Map<Long, Integer> mark = new HashMap<>();
        List<Long> ordered = new ArrayList<>();
        List<String> cyclePath = new ArrayList<>();
        for (Long pkgId : chosen.keySet()) {
            if (dfsOrder(pkgId, chosen, mark, ordered, cyclePath)) {
                issues.add(new ResolutionIssue("CYCLE", "ERROR", "检测到循环依赖：" + String.join(" → ", cyclePath), null));
                return fail(rootVersionId, issues, trace(finalConstraints));
            }
        }

        Set<Long> directPackages = new LinkedHashSet<>();
        for (DependencyRelation rel : relations("VERSION", rootVersionId)) {
            if (Integer.valueOf(1).equals(rel.getIsRequired())) {
                directPackages.add(rel.getTargetPackageId());
            }
        }
        directPackages.addAll(manualPackages);

        List<ResolvedDependency> resolved = new ArrayList<>();
        for (Long pkgId : ordered) {
            DepVersion dv = chosen.get(pkgId);
            DepPackage pkg = packageMapper.selectById(pkgId);
            DepFile file = depFileMapper.selectList(new LambdaQueryWrapper<DepFile>()
                    .eq(DepFile::getDepVersionId, dv.getId()).orderByAsc(DepFile::getId)).stream().findFirst().orElse(null);
            if (file == null) {
                issues.add(new ResolutionIssue("MISSING_FILE", "WARN",
                        "依赖 " + coord(pkg) + " v" + dv.getVersion() + " 尚未上传制品文件，启动预检会失败", coord(pkg)));
            }
            if ("DEPRECATED".equals(dv.getStatus())) {
                issues.add(new ResolutionIssue("DEPENDENCY_DEPRECATED", "WARN",
                        "依赖 " + coord(pkg) + " v" + dv.getVersion() + " 已弃用，仍按固定选择保留", coord(pkg)));
            }
            resolved.add(new ResolvedDependency(pkgId, pkg.getNamespace(), pkg.getName(),
                    pkg.getDisplayName() == null ? pkg.getName() : pkg.getDisplayName(),
                    dv.getId(), dv.getVersion(), file == null ? null : file.getId(), file == null ? null : file.getFileName(),
                    file == null ? null : file.getSize(), file == null ? null : file.getSha256(),
                    manualPackages.contains(pkgId), directPackages.contains(pkgId)));
        }

        // 人工维护的不兼容规则
        for (DepConflict conflict : conflictMapper.selectList(new LambdaQueryWrapper<DepConflict>().eq(DepConflict::getEnabled, 1))) {
            DepVersion a = findChosenByPackage(chosen, conflict.getPackageAId());
            DepVersion b = findChosenByPackage(chosen, conflict.getPackageBId());
            if (a == null || b == null) {
                continue;
            }
            DepPackage pa = packageMapper.selectById(conflict.getPackageAId());
            DepPackage pb = packageMapper.selectById(conflict.getPackageBId());
            boolean matchA = rangeMatchesOrAny(conflict.getVersionRangeA(), a.getVersion(), conflict, issues);
            boolean matchB = rangeMatchesOrAny(conflict.getVersionRangeB(), b.getVersion(), conflict, issues);
            if (matchA && matchB) {
                String level = "WARN".equalsIgnoreCase(conflict.getLevel()) ? "WARN" : "ERROR";
                String reason = StringUtils.hasText(conflict.getReason()) ? conflict.getReason() : "两个依赖版本不兼容";
                issues.add(new ResolutionIssue("CONFLICT", level,
                        coord(pa) + "@" + a.getVersion() + " 与 " + coord(pb) + "@" + b.getVersion() + " 冲突：" + reason,
                        coord(pa)));
            }
        }

        // 可选依赖建议
        Map<String, OptionalSuggestion> suggestions = new LinkedHashMap<>();
        collectOptional("VERSION", rootVersionId, rootOrigin, chosen, suggestions);
        for (DepVersion dv : chosen.values()) {
            collectOptional("DEP_VERSION", dv.getId(), coordOfDepVersion(dv) + "@" + dv.getVersion(), chosen, suggestions);
        }

        boolean success = issues.stream().noneMatch(i -> "ERROR".equals(i.level()));
        return new ResolutionResult(success, rootVersionId, success ? resolved : List.of(),
                success ? new ArrayList<>(suggestions.values()) : List.of(), issues, trace(finalConstraints));
    }

    private void collectOptional(String ownerType, Long ownerId, String origin, Map<Long, DepVersion> chosen,
                                 Map<String, OptionalSuggestion> suggestions) {
        for (DependencyRelation rel : relations(ownerType, ownerId)) {
            if (Integer.valueOf(1).equals(rel.getIsRequired())) {
                continue;
            }
            DepPackage pkg = packageMapper.selectById(rel.getTargetPackageId());
            if (pkg == null || chosen.containsKey(pkg.getId())) {
                continue;
            }
            String key = coord(pkg);
            if (suggestions.containsKey(key)) {
                continue;
            }
            Constraint c = toConstraintQuiet(rel, origin, true);
            if (c == null) {
                continue;
            }
            List<DepVersion> candidates = depVersionMapper.selectList(new LambdaQueryWrapper<DepVersion>()
                    .eq(DepVersion::getPackageId, pkg.getId()).eq(DepVersion::getStatus, "RELEASED"));
            DepVersion best = candidates.stream().filter(c::matches)
                    .max(Comparator.comparing((DepVersion v) -> safeSemVer(v.getVersion())).thenComparing(DepVersion::getId))
                    .orElse(null);
            if (best == null) {
                continue;
            }
            String range = rel.getTargetVersionId() != null ? "=指定版本" : rel.getVersionRange();
            suggestions.put(key, new OptionalSuggestion(pkg.getId(), pkg.getNamespace(), pkg.getName(),
                    pkg.getDisplayName() == null ? pkg.getName() : pkg.getDisplayName(), best.getId(), best.getVersion(),
                    range, origin));
        }
    }

    private boolean rangeMatchesOrAny(String rangeText, String version, DepConflict conflict, List<ResolutionIssue> issues) {
        if (!StringUtils.hasText(rangeText) || "*".equals(rangeText.trim())) {
            return true;
        }
        try {
            return VersionRange.parse(rangeText).matches(SemVer.parse(version));
        } catch (IllegalArgumentException e) {
            issues.add(new ResolutionIssue("RULE_INVALID", "WARN",
                    "不兼容规则 #" + conflict.getId() + " 的版本范围无效：" + rangeText, null));
            return false;
        }
    }

    private DepVersion findChosenByPackage(Map<Long, DepVersion> chosen, Long packageId) {
        return chosen.values().stream().filter(v -> Objects.equals(v.getPackageId(), packageId)).findFirst().orElse(null);
    }

    private boolean dfsOrder(Long pkgId, Map<Long, DepVersion> chosen, Map<Long, Integer> mark,
                             List<Long> ordered, List<String> cyclePath) {
        Integer state = mark.get(pkgId);
        if (state != null && state == 2) {
            return false;
        }
        if (state != null && state == 1) {
            if (cyclePath.isEmpty()) {
                cyclePath.add(coordOfPackage(pkgId));
            }
            return true;
        }
        mark.put(pkgId, 1);
        DepVersion dv = chosen.values().stream().filter(v -> v.getPackageId().equals(pkgId)).findFirst().orElse(null);
        if (dv != null) {
            for (DependencyRelation rel : relations("DEP_VERSION", dv.getId())) {
                if (!Integer.valueOf(1).equals(rel.getIsRequired())) {
                    continue;
                }
                if (chosen.values().stream().anyMatch(v -> v.getPackageId().equals(rel.getTargetPackageId()))) {
                    cyclePath.add(coordOfPackage(pkgId));
                    boolean cycle = dfsOrder(rel.getTargetPackageId(), chosen, mark, ordered, cyclePath);
                    cyclePath.remove(cyclePath.size() - 1);
                    if (cycle) {
                        return true;
                    }
                }
            }
        }
        mark.put(pkgId, 2);
        ordered.add(pkgId);
        return false;
    }

    private String coordOfPackage(Long packageId) {
        DepPackage pkg = packageMapper.selectById(packageId);
        return pkg == null ? "#" + packageId : coord(pkg);
    }

    private Constraint toConstraint(DependencyRelation rel, String origin, boolean manual, List<ResolutionIssue> issues) {
        VersionRange range = null;
        if (StringUtils.hasText(rel.getVersionRange())) {
            try {
                range = VersionRange.parse(rel.getVersionRange());
            } catch (IllegalArgumentException e) {
                DepPackage pkg = packageMapper.selectById(rel.getTargetPackageId());
                String error = "依赖 " + (pkg == null ? "#" + rel.getTargetPackageId() : coord(pkg)) + " 的版本范围无效：" + rel.getVersionRange();
                if (Integer.valueOf(1).equals(rel.getIsRequired())) {
                    issues.add(new ResolutionIssue("INVALID_RANGE", "ERROR", error, pkg == null ? null : coord(pkg)));
                }
                return null;
            }
        }
        if (rel.getTargetVersionId() != null) {
            DepVersion pinned = depVersionMapper.selectById(rel.getTargetVersionId());
            DepPackage pkg = packageMapper.selectById(rel.getTargetPackageId());
            if (pinned == null || !pinned.getPackageId().equals(rel.getTargetPackageId())) {
                issues.add(new ResolutionIssue("PINNED_MISSING", "ERROR",
                        "依赖 " + (pkg == null ? "#" + rel.getTargetPackageId() : coord(pkg)) + " 指定的版本 #" + rel.getTargetVersionId() + " 不存在",
                        pkg == null ? null : coord(pkg)));
                return null;
            }
            return new Constraint(rel.getTargetVersionId(), range, origin, manual);
        }
        if (range == null) {
            DepPackage pkg = packageMapper.selectById(rel.getTargetPackageId());
            issues.add(new ResolutionIssue("INVALID_RANGE", "ERROR",
                    "依赖 " + (pkg == null ? "#" + rel.getTargetPackageId() : coord(pkg)) + " 缺少版本范围", null));
            return null;
        }
        return new Constraint(null, range, origin, manual);
    }

    private Constraint toConstraintQuiet(DependencyRelation rel, String origin, boolean manual) {
        List<ResolutionIssue> ignored = new ArrayList<>();
        return toConstraint(rel, origin, manual, ignored);
    }

    private String noSolutionMessage(DepPackage pkg, List<Constraint> constraints, List<DepVersion> candidates) {
        String need = constraints.stream().map(Constraint::describe).collect(Collectors.joining("；"));
        StringBuilder sb = new StringBuilder();
        sb.append("依赖包 ").append(coord(pkg)).append(" 无满足全部约束的已发布版本。需要：").append(need);
        if (candidates.isEmpty()) {
            sb.append("。该依赖包暂时没有已发布版本");
        } else {
            String available = candidates.stream().map(DepVersion::getVersion).sorted().collect(Collectors.joining("、"));
            sb.append("。当前可用于解析的版本：").append(available);
        }
        return sb.toString();
    }

    private List<DependencyRelation> relations(String ownerType, Long ownerId) {
        return relationMapper.selectList(new LambdaQueryWrapper<DependencyRelation>()
                .eq(DependencyRelation::getOwnerType, ownerType)
                .eq(DependencyRelation::getOwnerId, ownerId)
                .orderByAsc(DependencyRelation::getId));
    }

    private List<ConstraintTrace> trace(Map<Long, List<Constraint>> constraints) {
        List<ConstraintTrace> result = new ArrayList<>();
        for (Map.Entry<Long, List<Constraint>> entry : constraints.entrySet()) {
            DepPackage pkg = packageMapper.selectById(entry.getKey());
            String coord = pkg == null ? "#" + entry.getKey() : coord(pkg);
            List<String> lines = entry.getValue().stream().map(Constraint::describe).toList();
            result.add(new ConstraintTrace(coord, lines));
        }
        result.sort(Comparator.comparing(ConstraintTrace::packageCoordinate));
        return result;
    }

    private ResolutionResult fail(Long versionId, List<ResolutionIssue> issues, List<ConstraintTrace> trace) {
        return new ResolutionResult(false, versionId, List.of(), List.of(), issues, trace);
    }

    private ResolutionResult fail(Long versionId, List<ResolutionIssue> issues, Map<Long, List<Constraint>> constraints) {
        return fail(versionId, issues, trace(constraints));
    }

    private static String coord(DepPackage pkg) {
        return pkg.getNamespace() + ":" + pkg.getName();
    }

    private String coordOfDepVersion(DepVersion dv) {
        DepPackage pkg = dv == null ? null : packageMapper.selectById(dv.getPackageId());
        return pkg == null ? "dep#package-" + (dv == null ? "?" : dv.getPackageId()) : coord(pkg);
    }

    private static SemVer safeSemVer(String text) {
        try {
            return SemVer.parse(text);
        } catch (IllegalArgumentException e) {
            return SemVer.of(0, 0, 0);
        }
    }
}
