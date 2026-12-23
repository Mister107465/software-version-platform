package com.example.versionplatform.log.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.versionplatform.common.BusinessException;
import com.example.versionplatform.common.HashUtil;
import com.example.versionplatform.config.AppProperties;
import com.example.versionplatform.instance.dto.InstanceDtos.LaunchPrecheckItem;
import com.example.versionplatform.instance.dto.InstanceDtos.LaunchPrecheckReport;
import com.example.versionplatform.instance.entity.Instance;
import com.example.versionplatform.instance.service.InstanceService;
import com.example.versionplatform.log.dto.LogDtos.LogDetailVO;
import com.example.versionplatform.log.dto.LogDtos.LogFileVO;
import com.example.versionplatform.log.dto.LogDtos.LogIssueVO;
import com.example.versionplatform.log.entity.LogFile;
import com.example.versionplatform.log.entity.LogIssue;
import com.example.versionplatform.log.mapper.LogFileMapper;
import com.example.versionplatform.log.mapper.LogIssueMapper;
import com.example.versionplatform.security.SecurityUtil;
import com.example.versionplatform.storage.StorageService;
import com.example.versionplatform.system.service.AuditService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.zip.GZIPInputStream;

@Slf4j
@Service
@RequiredArgsConstructor
public class LogService {

    private static final long MAX_UPLOAD_BYTES = 10L * 1024 * 1024;
    private static final int MAX_DECOMPRESSED_BYTES = 5 * 1024 * 1024;
    private static final int MAX_PREVIEW_CHARS = 30000;
    private static final DateTimeFormatter FILE_TIME = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");

    private final LogFileMapper logFileMapper;
    private final LogIssueMapper logIssueMapper;
    private final InstanceService instanceService;
    private final StorageService storageService;
    private final LogRuleEngine ruleEngine;
    private final AppProperties properties;
    private final AuditService auditService;

    // ------------------------------------------------------------------ 上传与解析

    @Transactional
    public LogDetailVO upload(Long instanceId, MultipartFile file) {
        Instance instance = instanceService.requireOwned(instanceId);
        if (file == null || file.isEmpty()) {
            throw BusinessException.badRequest("上传日志文件不能为空");
        }
        if (file.getSize() > MAX_UPLOAD_BYTES) {
            throw BusinessException.badRequest("日志文件不能超过 10MB");
        }
        String originalName = HashUtil.sanitizeFileName(file.getOriginalFilename());
        String lower = originalName.toLowerCase(Locale.ROOT);
        if (!(lower.endsWith(".log") || lower.endsWith(".txt") || lower.endsWith(".gz"))) {
            throw BusinessException.badRequest("仅支持 .log、.txt 或 .gz 格式的日志文件");
        }
        byte[] raw;
        try {
            raw = file.getBytes();
        } catch (IOException e) {
            throw BusinessException.badRequest("读取上传日志失败");
        }
        boolean gzip = lower.endsWith(".gz") || isGzip(raw);
        String text;
        try {
            text = gzip ? new String(gunzip(raw, MAX_DECOMPRESSED_BYTES), StandardCharsets.UTF_8) : new String(raw, StandardCharsets.UTF_8);
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            throw BusinessException.badRequest("日志文件无法读取或解压：" + e.getMessage());
        }
        if (!StringUtils.hasText(text)) {
            throw BusinessException.badRequest("日志文件内容为空");
        }
        LocalDateTime now = LocalDateTime.now();
        String key = "logs/" + instanceId + "/" + UUID.randomUUID().toString().replace("-", "") + "_" + originalName;
        String contentType = StringUtils.hasText(file.getContentType()) ? file.getContentType() : (gzip ? "application/gzip" : "text/plain");
        storageService.put(key, raw, contentType);

        LogFile logFile = new LogFile();
        logFile.setInstanceId(instanceId);
        logFile.setUserId(SecurityUtil.currentUserId());
        logFile.setLogType("USER_UPLOAD");
        logFile.setFileName(originalName);
        logFile.setStorageKey(key);
        logFile.setSize((long) raw.length);
        logFile.setParseStatus("PENDING");
        logFile.setCreatedAt(now);
        logFileMapper.insert(logFile);

        int count = parseAndSave(logFile, text);
        auditService.record("log", "upload", "log-file", logFile.getId(),
                "实例 #" + instanceId + " 上传日志 " + originalName + "，解析出 " + count + " 项问题");
        return detail(logFile.getId());
    }

    private int parseAndSave(LogFile logFile, String text) {
        try {
            List<LogIssue> issues = ruleEngine.analyze(text);
            for (LogIssue issue : issues) {
                issue.setLogId(logFile.getId());
                logIssueMapper.insert(issue);
            }
            long errors = issues.stream().filter(i -> "ERROR".equals(i.getSeverity())).count();
            long warns = issues.stream().filter(i -> "WARN".equals(i.getSeverity())).count();
            logFile.setParseStatus("DONE");
            logFile.setParseMessage(issues.isEmpty() ? "未发现明显错误或警告"
                    : "发现 " + issues.size() + " 项需关注（错误 " + errors + " 项，警告 " + warns + " 项）");
            logFileMapper.updateById(logFile);
            return issues.size();
        } catch (Exception e) {
            log.warn("日志解析失败 logId={}", logFile.getId(), e);
            logFile.setParseStatus("FAILED");
            logFile.setParseMessage("日志解析失败：" + (e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage()));
            logFileMapper.updateById(logFile);
            return 0;
        }
    }

    // ------------------------------------------------------------------ 平台自动预检日志

    public void createPrecheckLog(Instance instance, LaunchPrecheckReport report, Long userId) {
        LocalDateTime now = LocalDateTime.now();
        StringBuilder sb = new StringBuilder();
        sb.append("云帆版本站 · 启动预检日志\n");
        sb.append("生成时间：").append(now).append("\n");
        sb.append("实例：").append(instance.getName()).append(" (#").append(instance.getId()).append(")\n");
        sb.append("软件：").append(instance.getSoftwareId()).append(" / 版本：v").append(instance.getVersionId()).append("\n");
        sb.append("预检结果：").append(report.status()).append("\n");
        sb.append("------------------------------------------------------------\n");
        for (LaunchPrecheckItem item : report.items()) {
            sb.append("[").append(item.level()).append("] ").append(item.code()).append(" ").append(item.title()).append("\n");
            sb.append("       ").append(item.detail()).append("\n");
        }
        byte[] bytes = sb.toString().getBytes(StandardCharsets.UTF_8);
        String fileName = "precheck-" + now.format(FILE_TIME) + ".log";
        String key = "logs/" + instance.getId() + "/precheck_" + UUID.randomUUID().toString().replace("-", "") + "_" + fileName;
        storageService.put(key, bytes, "text/plain;charset=UTF-8");

        LogFile logFile = new LogFile();
        logFile.setInstanceId(instance.getId());
        logFile.setUserId(userId);
        logFile.setLogType("PRECHECK");
        logFile.setFileName(fileName);
        logFile.setStorageKey(key);
        logFile.setSize((long) bytes.length);
        long errorCount = report.items().stream().filter(i -> "ERROR".equals(i.level())).count();
        long warnCount = report.items().stream().filter(i -> "WARN".equals(i.level())).count();
        logFile.setParseStatus("DONE");
        logFile.setParseMessage("启动预检结果：" + report.status() + "（失败 " + errorCount + " 项，警告 " + warnCount + " 项）");
        logFile.setCreatedAt(now);
        logFileMapper.insert(logFile);

        int lineNo = 1;
        for (LaunchPrecheckItem item : report.items()) {
            if (!"ERROR".equals(item.level()) && !"WARN".equals(item.level())) {
                continue;
            }
            LogIssue issue = new LogIssue();
            issue.setLogId(logFile.getId());
            issue.setLineNo(lineNo++);
            issue.setSeverity("ERROR".equals(item.level()) ? "ERROR" : "WARN");
            issue.setRuleCode(item.code());
            issue.setTitle(item.title());
            issue.setDetail(item.detail().length() > 500 ? item.detail().substring(0, 500) + "…" : item.detail());
            issue.setSuggestion("请根据启动预检提示修复后重新生成启动方案。");
            logIssueMapper.insert(issue);
        }
    }

    // ------------------------------------------------------------------ 查询

    public List<LogFileVO> listByInstance(Long instanceId) {
        instanceService.requireOwnedRead(instanceId);
        List<LogFile> files = logFileMapper.selectList(new LambdaQueryWrapper<LogFile>()
                .eq(LogFile::getInstanceId, instanceId)
                .orderByDesc(LogFile::getCreatedAt).orderByDesc(LogFile::getId));
        List<LogFileVO> result = new ArrayList<>();
        for (LogFile file : files) {
            result.add(toVO(file));
        }
        return result;
    }

    public LogDetailVO detail(Long logId) {
        LogFile logFile = requireLog(logId);
        instanceService.requireOwnedRead(logFile.getInstanceId());
        return buildDetail(logFile);
    }

    private LogDetailVO buildDetail(LogFile logFile) {
        List<LogIssue> issues = logIssueMapper.selectList(new LambdaQueryWrapper<LogIssue>()
                .eq(LogIssue::getLogId, logFile.getId())
                .orderByAsc(LogIssue::getLineNo).orderByAsc(LogIssue::getId));
        List<LogIssueVO> issueVOs = issues.stream().map(i -> new LogIssueVO(i.getId(), i.getLineNo(), i.getSeverity(),
                i.getRuleCode(), i.getTitle(), i.getDetail(), i.getSuggestion())).toList();
        String preview = null;
        try {
            byte[] raw = readAll(storageService.getStream(logFile.getStorageKey()));
            byte[] textBytes = isGzip(raw) ? gunzip(raw, MAX_DECOMPRESSED_BYTES) : raw;
            preview = new String(textBytes, StandardCharsets.UTF_8);
            if (preview.length() > MAX_PREVIEW_CHARS) {
                preview = preview.substring(0, MAX_PREVIEW_CHARS) + "\n…（内容过长，仅预览前 " + MAX_PREVIEW_CHARS + " 个字符）";
            }
        } catch (Exception e) {
            preview = null;
        }
        return new LogDetailVO(toVO(logFile), issueVOs, preview);
    }

    public record RawFile(String fileName, byte[] content, String contentType) {
    }

    public RawFile rawFile(Long logId) {
        LogFile logFile = requireLog(logId);
        instanceService.requireOwnedRead(logFile.getInstanceId());
        try {
            byte[] bytes = readAll(storageService.getStream(logFile.getStorageKey()));
            boolean gzip = logFile.getFileName().toLowerCase(Locale.ROOT).endsWith(".gz");
            return new RawFile(logFile.getFileName(), bytes, gzip ? "application/gzip" : "text/plain;charset=UTF-8");
        } catch (Exception e) {
            throw BusinessException.notFound("日志文件在存储中不存在");
        }
    }

    private LogFileVO toVO(LogFile f) {
        List<LogIssue> issues = logIssueMapper.selectList(new LambdaQueryWrapper<LogIssue>().eq(LogIssue::getLogId, f.getId()));
        long errors = issues.stream().filter(i -> "ERROR".equals(i.getSeverity())).count();
        long warns = issues.stream().filter(i -> "WARN".equals(i.getSeverity())).count();
        return new LogFileVO(f.getId(), f.getInstanceId(), f.getUserId(), f.getLogType(), f.getFileName(), f.getSize(),
                f.getParseStatus(), f.getParseMessage(), f.getCreatedAt(), issues.size(), errors, warns);
    }

    // ------------------------------------------------------------------ 删除与保留

    @Transactional
    public void delete(Long logId) {
        LogFile logFile = requireLog(logId);
        instanceService.requireOwnedRead(logFile.getInstanceId());
        removeLog(logFile);
        auditService.record("log", "delete", "log-file", logId, "删除日志 " + logFile.getFileName());
    }

    private void removeLog(LogFile logFile) {
        logIssueMapper.delete(new LambdaQueryWrapper<LogIssue>().eq(LogIssue::getLogId, logFile.getId()));
        logFileMapper.deleteById(logFile.getId());
        storageService.delete(logFile.getStorageKey());
    }

    @Scheduled(cron = "0 30 3 * * *")
    @Transactional
    public void cleanupExpired() {
        int days = Math.max(1, properties.getLogRetentionDays());
        LocalDateTime threshold = LocalDateTime.now().minusDays(days);
        List<LogFile> expired = logFileMapper.selectList(new LambdaQueryWrapper<LogFile>()
                .lt(LogFile::getCreatedAt, threshold));
        for (LogFile file : expired) {
            removeLog(file);
        }
        if (!expired.isEmpty()) {
            log.info("已清理过期日志 {} 条（保留 {} 天）", expired.size(), days);
        }
    }

    private LogFile requireLog(Long logId) {
        LogFile logFile = logFileMapper.selectById(logId);
        if (logFile == null) {
            throw BusinessException.notFound("日志不存在");
        }
        return logFile;
    }

    // ------------------------------------------------------------------ 工具

    private static boolean isGzip(byte[] bytes) {
        return bytes != null && bytes.length >= 2 && (bytes[0] & 0xFF) == 0x1F && (bytes[1] & 0xFF) == 0x8B;
    }

    private static byte[] gunzip(byte[] bytes, int limit) throws IOException {
        try (GZIPInputStream gz = new GZIPInputStream(new ByteArrayInputStream(bytes));
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192];
            int read;
            int total = 0;
            while ((read = gz.read(buffer)) != -1) {
                total += read;
                if (total > limit) {
                    throw BusinessException.badRequest("日志解压后超过 " + (limit / 1024 / 1024) + "MB 限制");
                }
                out.write(buffer, 0, read);
            }
            return out.toByteArray();
        }
    }

    private static byte[] readAll(InputStream in) throws IOException {
        try (InputStream input = in; ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192];
            int read;
            while ((read = input.read(buffer)) != -1) {
                out.write(buffer, 0, read);
            }
            return out.toByteArray();
        }
    }
}
