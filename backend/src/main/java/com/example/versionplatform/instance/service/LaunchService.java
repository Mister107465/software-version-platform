package com.example.versionplatform.instance.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.versionplatform.common.BusinessException;
import com.example.versionplatform.common.HashUtil;
import com.example.versionplatform.distribution.dto.ResolutionDtos.ResolutionIssue;
import com.example.versionplatform.distribution.dto.ResolutionDtos.ResolutionResult;
import com.example.versionplatform.distribution.dto.ResolutionDtos.ResolvedDependency;
import com.example.versionplatform.distribution.dto.TicketDtos.TicketRequest;
import com.example.versionplatform.distribution.dto.TicketDtos.TicketResponse;
import com.example.versionplatform.distribution.entity.DepFile;
import com.example.versionplatform.distribution.entity.DepVersion;
import com.example.versionplatform.distribution.entity.DepPackage;
import com.example.versionplatform.distribution.mapper.DepFileMapper;
import com.example.versionplatform.distribution.mapper.DepPackageMapper;
import com.example.versionplatform.distribution.mapper.DepVersionMapper;
import com.example.versionplatform.distribution.service.FileDownloadService;
import com.example.versionplatform.instance.dto.InstanceDtos.LaunchPrecheckItem;
import com.example.versionplatform.instance.dto.InstanceDtos.LaunchPrecheckReport;
import com.example.versionplatform.instance.dto.InstanceDtos.LaunchRecordVO;
import com.example.versionplatform.instance.entity.Instance;
import com.example.versionplatform.instance.entity.InstanceLock;
import com.example.versionplatform.instance.entity.LaunchRecord;
import com.example.versionplatform.instance.mapper.InstanceLockMapper;
import com.example.versionplatform.instance.mapper.LaunchRecordMapper;
import com.example.versionplatform.log.service.LogService;
import com.example.versionplatform.security.SecurityUtil;
import com.example.versionplatform.software.entity.AppSoftware;
import com.example.versionplatform.software.entity.SoftwareVersion;
import com.example.versionplatform.software.entity.VersionFile;
import com.example.versionplatform.software.mapper.AppSoftwareMapper;
import com.example.versionplatform.software.mapper.SoftwareVersionMapper;
import com.example.versionplatform.software.mapper.VersionFileMapper;
import com.example.versionplatform.storage.StorageService;
import com.example.versionplatform.system.service.AuditService;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Service
@Slf4j
@RequiredArgsConstructor
public class LaunchService {

    private final InstanceService instanceService;
    private final InstanceLockMapper lockMapper;
    private final LaunchRecordMapper launchRecordMapper;
    private final SoftwareVersionMapper versionMapper;
    private final AppSoftwareMapper softwareMapper;
    private final VersionFileMapper versionFileMapper;
    private final DepVersionMapper depVersionMapper;
    private final DepFileMapper depFileMapper;
    private final DepPackageMapper depPackageMapper;
    private final InstanceConfigService configService;
    private final StorageService storageService;
    private final FileDownloadService fileDownloadService;
    private final ObjectMapper objectMapper;
    private final AuditService auditService;
    private final LogService logService;

    // ------------------------------------------------------------------ 启动预检

    public LaunchPrecheckReport precheck(Long instanceId) {
        Instance instance = instanceService.requireOwned(instanceId);
        return runPrecheck(instance);
    }

    private LaunchPrecheckReport runPrecheck(Instance instance) {
        List<LaunchPrecheckItem> items = new ArrayList<>();
        SoftwareVersion version = versionMapper.selectById(instance.getVersionId());
        if (version == null) {
            add(items, "VERSION_MISSING", "ERROR", "软件版本不存在", "实例引用的版本 #" + instance.getVersionId() + " 已被删除");
        } else if ("RELEASED".equals(version.getStatus())) {
            add(items, "VERSION_STATUS", "PASS", "版本状态可启动", "软件 " + instance.getSoftwareId() + " 版本 v" + version.getVersionNo() + " 处于已发布状态");
        } else if ("DEPRECATED".equals(version.getStatus())) {
            add(items, "VERSION_STATUS", "WARN", "版本已弃用", "版本 v" + version.getVersionNo() + " 已弃用，仍可生成启动方案，建议升级");
        } else {
            add(items, "VERSION_STATUS", "ERROR", "版本当前不可启动", "版本 v" + version.getVersionNo() + " 状态为 " + version.getStatus() + "（已召回或未发布），请切换版本");
        }

        InstanceLock lock = lockMapper.selectOne(new LambdaQueryWrapper<InstanceLock>()
                .eq(InstanceLock::getInstanceId, instance.getId()));
        ResolutionResult resolution = null;
        if (lock == null) {
            add(items, "LOCK_MISSING", "ERROR", "缺少依赖锁定清单", "请先在实例依赖页执行依赖解析");
        } else {
            resolution = parseManifest(lock.getManifestJson());
            if (!"VALID".equals(lock.getStatus())) {
                add(items, "LOCK_OUTDATED", "ERROR", "依赖锁定清单已过期", "请重新解析依赖后再启动");
            } else if (!Objects.equals(lock.getVersionId(), instance.getVersionId())) {
                add(items, "LOCK_VERSION_MISMATCH", "ERROR", "锁定清单与实例版本不一致", "请重新解析依赖");
            } else if (resolution == null || !resolution.success()) {
                add(items, "LOCK_INVALID", "ERROR", "锁定清单内容无效", "锁定清单无法解析或包含未解决的冲突，请重新解析依赖");
            } else {
                add(items, "LOCK_VALID", "PASS", "依赖锁定清单有效", "锁定 " + resolution.resolved().size() + " 个依赖，清单哈希 " + lock.getManifestHash().substring(0, 16) + "…");
                for (ResolutionIssue issue : resolution.issues()) {
                    if ("WARN".equals(issue.level())) {
                        add(items, "RESOLVE_" + issue.code(), "WARN", "依赖解析告警", issue.message());
                    }
                }
            }
        }

        // 版本主文件校验
        if (version != null) {
            List<VersionFile> files = versionFileMapper.selectList(new LambdaQueryWrapper<VersionFile>()
                    .eq(VersionFile::getVersionId, version.getId()).orderByAsc(VersionFile::getId));
            VersionFile primary = files.stream().filter(f -> Integer.valueOf(1).equals(f.getIsPrimary())).findFirst()
                    .orElse(files.isEmpty() ? null : files.get(0));
            if (primary == null) {
                add(items, "VERSION_FILE_MISSING", "ERROR", "缺少版本主文件", "版本 v" + version.getVersionNo() + " 没有上传制品文件");
            } else {
                String err = verifyFile(primary.getStorageKey(), primary.getSize(), primary.getSha256());
                if (err == null) {
                    add(items, "VERSION_FILE_OK", "PASS", "版本主文件校验通过", primary.getFileName() + "（" + primary.getSize() + " B，SHA-256 一致）");
                } else {
                    add(items, "VERSION_FILE_BROKEN", "ERROR", "版本主文件不可用", primary.getFileName() + "：" + err);
                }
            }
        }

        // 依赖状态与文件校验
        if (resolution != null && resolution.success()) {
            for (ResolvedDependency dep : resolution.resolved()) {
                String coord = dep.namespace() + ":" + dep.packageName() + "@" + dep.version();
                DepVersion dv = depVersionMapper.selectById(dep.versionId());
                if (dv == null) {
                    add(items, "DEP_MISSING", "ERROR", "依赖版本不存在", coord + " 的版本记录已被删除，请重新解析依赖");
                    continue;
                }
                if ("YANKED".equals(dv.getStatus()) || "DRAFT".equals(dv.getStatus())) {
                    add(items, "DEP_STATUS", "ERROR", "依赖版本不可用", coord + " 当前状态为 " + dv.getStatus() + "，请移除或升级该依赖后重新解析");
                } else if ("DEPRECATED".equals(dv.getStatus())) {
                    add(items, "DEP_STATUS", "WARN", "依赖版本已弃用", coord + " 已弃用，仍可启动，建议升级");
                }
                DepFile df = dep.fileId() == null ? null : depFileMapper.selectById(dep.fileId());
                if (df == null) {
                    add(items, "DEP_FILE_MISSING", "ERROR", "依赖缺少制品文件", coord + " 没有可用的制品文件记录");
                } else {
                    String err = verifyFile(df.getStorageKey(), df.getSize(), df.getSha256());
                    if (err == null) {
                        add(items, "DEP_FILE_OK", "PASS", "依赖文件校验通过", df.getFileName() + "（" + df.getSize() + " B，SHA-256 一致）");
                    } else {
                        add(items, "DEP_FILE_BROKEN", "ERROR", "依赖文件不可用", coord + " 的 " + df.getFileName() + "：" + err);
                    }
                }
            }
        }

        // 配置校验
        List<String> configErrors = configService.validateEffective(instance.getId());
        if (configErrors.isEmpty()) {
            add(items, "CONFIG_OK", "PASS", "配置校验通过", "内存、主类、窗口、语言等配置项均在允许范围内");
        } else {
            for (String msg : configErrors) {
                add(items, "CONFIG_INVALID", "ERROR", "配置项不合法", msg);
            }
        }

        boolean hasError = items.stream().anyMatch(i -> "ERROR".equals(i.level()));
        boolean hasWarn = items.stream().anyMatch(i -> "WARN".equals(i.level()));
        String status = hasError ? "FAIL" : (hasWarn ? "WARN" : "PASS");
        return new LaunchPrecheckReport(status, !hasError, List.copyOf(items), LocalDateTime.now());
    }

    private void add(List<LaunchPrecheckItem> items, String code, String level, String title, String detail) {
        items.add(new LaunchPrecheckItem(code, level, title, detail));
    }

    private String verifyFile(String storageKey, long expectedSize, String expectedSha256) {
        try {
            if (!storageService.exists(storageKey)) {
                return "存储中的文件不存在";
            }
            long actualSize = storageService.size(storageKey);
            if (actualSize != expectedSize) {
                return "文件大小不一致：登记 " + expectedSize + " B，实际 " + actualSize + " B";
            }
            String actualHash;
            try (InputStream in = storageService.getStream(storageKey)) {
                actualHash = sha256(in);
            }
            if (!actualHash.equalsIgnoreCase(expectedSha256)) {
                return "SHA-256 校验不一致：登记 " + expectedSha256.substring(0, 12) + "…，实际 " + actualHash.substring(0, 12) + "…";
            }
            return null;
        } catch (Exception e) {
            return "读取文件失败：" + e.getMessage();
        }
    }

    private String sha256(InputStream in) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        byte[] buffer = new byte[8192];
        int read;
        while ((read = in.read(buffer)) != -1) {
            digest.update(buffer, 0, read);
        }
        return HexFormat.of().formatHex(digest.digest());
    }

    // ------------------------------------------------------------------ 启动编排

    @Transactional
    public LaunchRecordVO launch(Long instanceId) {
        Instance instance = instanceService.requireOwned(instanceId);
        LaunchPrecheckReport report = runPrecheck(instance);
        InstanceLock lock = lockMapper.selectOne(new LambdaQueryWrapper<InstanceLock>()
                .eq(InstanceLock::getInstanceId, instanceId));
        LocalDateTime now = LocalDateTime.now();
        String argsJson = null;
        String commandText = null;
        if (report.passed()) {
            Map<String, Object> manifest = buildManifest(instance, lock, now);
            argsJson = toPrettyJson(manifest);
            commandText = buildCommand(manifest);
        }
        LaunchRecord record = new LaunchRecord();
        record.setInstanceId(instanceId);
        record.setUserId(SecurityUtil.currentUserId());
        record.setManifestHash(lock == null ? "" : lock.getManifestHash());
        record.setArgsJson(argsJson);
        record.setCommandText(commandText);
        record.setPrecheckStatus(report.status());
        record.setPrecheckJson(toJson(report));
        record.setCreatedAt(now);
        launchRecordMapper.insert(record);
        auditService.record("launch", "generate", "launch-record", record.getId(),
                "实例 #" + instanceId + " 生成启动方案，预检状态 " + report.status());
        try {
            logService.createPrecheckLog(instance, report, SecurityUtil.currentUserId());
        } catch (Exception e) {
            log.warn("写入启动预检自动日志失败 instanceId={}", instanceId, e);
        }
        return toVO(record);
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> buildManifest(Instance instance, InstanceLock lock, LocalDateTime now) {
        SoftwareVersion version = versionMapper.selectById(instance.getVersionId());
        AppSoftware software = softwareMapper.selectById(instance.getSoftwareId());
        ResolutionResult resolution = parseManifest(lock.getManifestJson());
        Map<String, String> config = configService.effectiveValues(instance.getId());

        List<Map<String, Object>> files = new ArrayList<>();
        List<String> classpath = new ArrayList<>();
        for (ResolvedDependency dep : resolution.resolved()) {
            DepFile df = dep.fileId() == null ? null : depFileMapper.selectById(dep.fileId());
            if (df == null) {
                continue;
            }
            String relativePath = "libraries/" + df.getFileName();
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("role", "DEPENDENCY");
            entry.put("coordinate", dep.namespace() + ":" + dep.packageName() + "@" + dep.version());
            entry.put("fileName", df.getFileName());
            entry.put("relativePath", relativePath);
            entry.put("size", df.getSize());
            entry.put("sha256", df.getSha256());
            entry.put("fileType", "DEP_FILE");
            entry.put("fileId", df.getId());
            entry.put("ticketEndpoint", "/api/v1/files/ticket");
            files.add(entry);
            classpath.add(relativePath);
        }
        List<VersionFile> vfiles = versionFileMapper.selectList(new LambdaQueryWrapper<VersionFile>()
                .eq(VersionFile::getVersionId, version.getId()).orderByAsc(VersionFile::getId));
        VersionFile primary = vfiles.stream().filter(f -> Integer.valueOf(1).equals(f.getIsPrimary())).findFirst()
                .orElse(vfiles.get(0));
        String mainRelative = "client/" + primary.getFileName();
        Map<String, Object> mainEntry = new LinkedHashMap<>();
        mainEntry.put("role", "MAIN");
        mainEntry.put("coordinate", (software == null ? "software" : software.getCode()) + "@" + version.getVersionNo());
        mainEntry.put("fileName", primary.getFileName());
        mainEntry.put("relativePath", mainRelative);
        mainEntry.put("size", primary.getSize());
        mainEntry.put("sha256", primary.getSha256());
        mainEntry.put("fileType", "VERSION_FILE");
        mainEntry.put("fileId", primary.getId());
        mainEntry.put("ticketEndpoint", "/api/v1/files/ticket");
        files.add(mainEntry);
        classpath.add(mainRelative);

        List<String> jvmArgs = new ArrayList<>();
        jvmArgs.add("-Xms" + config.get("minMemoryMb") + "m");
        jvmArgs.add("-Xmx" + config.get("maxMemoryMb") + "m");
        jvmArgs.addAll(splitArgs(config.get("jvmArgs")));
        List<String> programArgs = new ArrayList<>(splitArgs(config.get("programArgs")));
        programArgs.add("--width");
        programArgs.add(config.get("windowWidth"));
        programArgs.add("--height");
        programArgs.add(config.get("windowHeight"));
        programArgs.add("--language");
        programArgs.add(config.get("language"));
        if ("true".equals(config.get("fullscreen"))) {
            programArgs.add("--fullscreen");
        }

        Map<String, Object> manifest = new LinkedHashMap<>();
        manifest.put("schemaVersion", "1.0");
        manifest.put("template", true);
        manifest.put("generatedAt", now.toString());
        manifest.put("note", "本清单由云帆版本站生成，仅作为外部启动器的启动方案参考；平台不会下载到本机或执行任何进程。");
        manifest.put("instance", Map.of("id", instance.getId(), "name", instance.getName()));
        manifest.put("software", Map.of("code", software == null ? "" : software.getCode(), "name", software == null ? "" : software.getName()));
        manifest.put("version", Map.of("id", version.getId(), "versionNo", version.getVersionNo(), "channel", version.getChannel()));
        manifest.put("placeholders", Map.of("INSTANCE_DIR", "${INSTANCE_DIR}", "CLASSPATH_SEPARATOR", ":"));
        manifest.put("mainClass", config.get("mainClass"));
        manifest.put("files", files);
        manifest.put("classpathOrder", classpath);
        manifest.put("jvmArgs", jvmArgs);
        manifest.put("programArgs", programArgs);
        manifest.put("config", config);
        manifest.put("verifiedManifestHash", lock.getManifestHash());
        return manifest;
    }

    @SuppressWarnings("unchecked")
    private String buildCommand(Map<String, Object> manifest) {
        List<String> jvmArgs = (List<String>) manifest.get("jvmArgs");
        List<String> classpath = (List<String>) manifest.get("classpathOrder");
        List<String> programArgs = (List<String>) manifest.get("programArgs");
        String mainClass = String.valueOf(manifest.get("mainClass"));
        StringBuilder sb = new StringBuilder();
        sb.append("INSTANCE_DIR=\"${INSTANCE_DIR:-./instance}\"\n");
        sb.append("java");
        for (String arg : jvmArgs) {
            sb.append(" ").append(shellQuote(arg));
        }
        sb.append(" \\\n  -cp \"");
        for (int i = 0; i < classpath.size(); i++) {
            if (i > 0) {
                sb.append(":");
            }
            sb.append("${INSTANCE_DIR}/").append(classpath.get(i));
        }
        sb.append("\" \\\n  ").append(mainClass);
        for (String arg : programArgs) {
            sb.append(" ").append(shellQuote(arg));
        }
        sb.append("\n");
        return sb.toString();
    }

    private List<String> splitArgs(String text) {
        if (!StringUtils.hasText(text)) {
            return List.of();
        }
        List<String> args = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean inSingle = false;
        boolean inDouble = false;
        boolean hasToken = false;
        char[] chars = text.toCharArray();
        for (int i = 0; i < chars.length; i++) {
            char c = chars[i];
            if (inSingle) {
                if (c == '\'') {
                    inSingle = false;
                } else {
                    current.append(c);
                }
            } else if (inDouble) {
                if (c == '"') {
                    inDouble = false;
                } else if (c == '\\' && i + 1 < chars.length && (chars[i + 1] == '"' || chars[i + 1] == '\\')) {
                    current.append(chars[++i]);
                } else {
                    current.append(c);
                }
            } else if (c == '\'') {
                inSingle = true;
                hasToken = true;
            } else if (c == '"') {
                inDouble = true;
                hasToken = true;
            } else if (Character.isWhitespace(c)) {
                if (current.length() > 0 || hasToken) {
                    args.add(current.toString());
                    current.setLength(0);
                    hasToken = false;
                }
            } else {
                current.append(c);
                hasToken = true;
            }
        }
        if (current.length() > 0 || hasToken) {
            args.add(current.toString());
        }
        return args;
    }

    private String shellQuote(String arg) {
        if (arg.matches("^[A-Za-z0-9_@%+=:,./-]+$")) {
            return arg;
        }
        return "'" + arg.replace("'", "'\\''") + "'";
    }

    // ------------------------------------------------------------------ 查询与导出

    public List<LaunchRecordVO> listRecords(Long instanceId) {
        instanceService.requireAccessible(instanceId);
        return launchRecordMapper.selectList(new LambdaQueryWrapper<LaunchRecord>()
                        .eq(LaunchRecord::getInstanceId, instanceId)
                        .orderByDesc(LaunchRecord::getId))
                .stream().map(this::toVO).toList();
    }

    public LaunchRecordVO getRecord(Long recordId) {
        LaunchRecord record = requireRecord(recordId);
        instanceService.requireAccessible(record.getInstanceId());
        return toVO(record);
    }

    private LaunchRecord requireRecord(Long recordId) {
        LaunchRecord record = launchRecordMapper.selectById(recordId);
        if (record == null) {
            throw BusinessException.notFound("启动记录不存在");
        }
        return record;
    }

    public LaunchRecordVO toVO(LaunchRecord record) {
        LaunchPrecheckReport report = null;
        Object manifest = null;
        try {
            if (StringUtils.hasText(record.getPrecheckJson())) {
                report = objectMapper.readValue(record.getPrecheckJson(), LaunchPrecheckReport.class);
            }
            if (StringUtils.hasText(record.getArgsJson())) {
                manifest = objectMapper.readValue(record.getArgsJson(), Object.class);
            }
        } catch (Exception ignored) {
            // 历史数据解析失败时字段保持 null
        }
        return new LaunchRecordVO(record.getId(), record.getInstanceId(), record.getUserId(), record.getManifestHash(),
                record.getPrecheckStatus(), report, record.getCommandText(), manifest, record.getCreatedAt());
    }

    public record ExportFile(String fileName, String contentType, byte[] content) {
    }

    public ExportFile export(Long recordId, String format) {
        LaunchRecord record = requireRecord(recordId);
        Instance instance = instanceService.requireOwned(record.getInstanceId());
        if (!StringUtils.hasText(record.getArgsJson()) || !StringUtils.hasText(record.getCommandText())) {
            throw BusinessException.conflict("该次启动预检未通过，没有可导出的启动方案，请先修复问题再重新生成");
        }
        String safeName = HashUtil.sanitizeFileName(instance.getName());
        if ("json".equalsIgnoreCase(format)) {
            return new ExportFile("launch-plan-" + safeName + "-" + record.getId() + ".json",
                    "application/json;charset=UTF-8", record.getArgsJson().getBytes(StandardCharsets.UTF_8));
        }
        if ("sh".equalsIgnoreCase(format)) {
            String script = "#!/usr/bin/env bash\n"
                    + "# 云帆版本站生成的启动脚本模板（仅作参考，需要由外部工具/用户在安装好文件的本机执行）\n"
                    + "# 实例：" + instance.getName() + " · 启动记录 #" + record.getId() + "\n"
                    + "# 请先将清单中的文件按相对路径放到实例目录（默认 ./instance），并确保本机已安装对应版本的 Java。\n"
                    + "set -euo pipefail\n"
                    + record.getCommandText();
            return new ExportFile("launch-" + safeName + "-" + record.getId() + ".sh", "text/x-shellscript;charset=UTF-8",
                    script.getBytes(StandardCharsets.UTF_8));
        }
        throw BusinessException.badRequest("只支持导出 json 或 sh 格式");
    }

    // ------------------------------------------------------------------ 实例批量下载清单

    public Map<String, Object> downloadManifest(Long instanceId) {
        Instance instance = instanceService.requireAccessible(instanceId);
        InstanceLock lock = lockMapper.selectOne(new LambdaQueryWrapper<InstanceLock>()
                .eq(InstanceLock::getInstanceId, instanceId));
        if (lock == null || !"VALID".equals(lock.getStatus())) {
            throw BusinessException.conflict("实例没有有效的依赖锁定清单，请先解析依赖");
        }
        ResolutionResult resolution = parseManifest(lock.getManifestJson());
        if (resolution == null || !resolution.success()) {
            throw BusinessException.conflict("实例锁定清单无效，请重新解析依赖");
        }
        SoftwareVersion version = versionMapper.selectById(instance.getVersionId());
        SoftwareVersion rootVersion = version;
        AppSoftware software = softwareMapper.selectById(instance.getSoftwareId());
        Long uid = SecurityUtil.currentUserId();
        List<Map<String, Object>> files = new ArrayList<>();
        for (ResolvedDependency dep : resolution.resolved()) {
            DepFile df = dep.fileId() == null ? null : depFileMapper.selectById(dep.fileId());
            if (df == null) {
                continue;
            }
            TicketResponse ticket = fileDownloadService.createTicket(new TicketRequest("DEP_FILE", df.getId(), instanceId), uid);
            files.add(downloadEntry("DEPENDENCY", dep.namespace() + ":" + dep.packageName() + "@" + dep.version(),
                    "libraries/" + df.getFileName(), "DEP_FILE", df.getId(), df.getFileName(), df.getSize(), df.getSha256(), ticket));
        }
        List<VersionFile> vfiles = versionFileMapper.selectList(new LambdaQueryWrapper<VersionFile>()
                .eq(VersionFile::getVersionId, rootVersion.getId()).orderByAsc(VersionFile::getId));
        VersionFile primary = vfiles.stream().filter(f -> Integer.valueOf(1).equals(f.getIsPrimary())).findFirst()
                .orElse(vfiles.isEmpty() ? null : vfiles.get(0));
        if (primary != null) {
            TicketResponse ticket = fileDownloadService.createTicket(new TicketRequest("VERSION_FILE", primary.getId(), instanceId), uid);
            files.add(downloadEntry("MAIN", (software == null ? "software" : software.getCode()) + "@" + rootVersion.getVersionNo(),
                    "client/" + primary.getFileName(), "VERSION_FILE", primary.getId(), primary.getFileName(), primary.getSize(), primary.getSha256(), ticket));
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("generatedAt", LocalDateTime.now().toString());
        result.put("note", "票据默认 " + fileDownloadService.ticketExpireSeconds() + " 秒内有效；过期后请重新获取清单。文件为演示/分发用制品，下载后请核对 SHA-256。");
        result.put("instanceId", instanceId);
        result.put("instanceName", instance.getName());
        result.put("software", software == null ? null : software.getName());
        result.put("versionNo", rootVersion.getVersionNo());
        result.put("lockHash", lock.getManifestHash());
        result.put("files", files);
        return result;
    }

    private Map<String, Object> downloadEntry(String role, String coordinate, String relativePath, String fileType,
                                              Long fileId, String fileName, Long size, String sha256, TicketResponse ticket) {
        Map<String, Object> entry = new LinkedHashMap<>();
        entry.put("role", role);
        entry.put("coordinate", coordinate);
        entry.put("relativePath", relativePath);
        entry.put("fileType", fileType);
        entry.put("fileId", fileId);
        entry.put("fileName", fileName);
        entry.put("size", size);
        entry.put("sha256", sha256);
        entry.put("url", ticket.url());
        entry.put("expiresAt", ticket.expiresAt());
        return entry;
    }

    private ResolutionResult parseManifest(String json) {
        try {
            return objectMapper.readValue(json, ResolutionResult.class);
        } catch (Exception e) {
            return null;
        }
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception e) {
            throw new IllegalStateException("JSON 序列化失败", e);
        }
    }

    private String toPrettyJson(Object value) {
        try {
            return objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(value);
        } catch (Exception e) {
            throw new IllegalStateException("JSON 序列化失败", e);
        }
    }
}
