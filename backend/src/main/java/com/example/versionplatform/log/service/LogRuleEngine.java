package com.example.versionplatform.log.service;

import com.example.versionplatform.log.entity.LogIssue;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * 日志规则引擎：逐行匹配已知故障模式，输出结构化问题与修复建议。
 * 规则顺序：具体故障 → 通用错误 → 通用警告；每一行命中第一条规则即停止。
 */
@Service
public class LogRuleEngine {

    private static final int MAX_ISSUES = 200;
    private static final int MAX_LINE_LENGTH = 500;

    private record Rule(String code, String title, String severity, String suggestion, Pattern pattern) {
    }

    private static final List<Rule> RULES = List.of(
            new Rule("R001", "Java 版本不匹配", "ERROR",
                    "请安装或切换到版本要求的 Java 运行时，并检查 JAVA_HOME 与 PATH 是否指向正确版本。",
                    compile("(UnsupportedClassVersionError|class file version \\d+.*only recognizes|requires (Java|JDK) \\d+|java version .* (is )?not supported|Java \\d+ or later is required|Compiled by a more recent version of the Java Runtime)")),
            new Rule("R002", "缺少依赖或主类", "ERROR",
                    "检查依赖锁定清单是否完整、对应文件是否已下载，并确认主类配置与文件相对路径正确。",
                    compile("(ClassNotFoundException|NoClassDefFoundError|Could not find or load main class|Unable to access jarfile|Missing (required )?dependenc(y|ies)|依赖.*缺失)")),
            new Rule("R003", "内存不足或内存参数无效", "ERROR",
                    "调大最大内存或关闭占用内存的程序；若本机内存有限，适当调低最大内存并确保不小于最小内存。",
                    compile("(OutOfMemoryError|Java heap space|GC overhead limit exceeded|Could not reserve enough space for .*heap|Invalid (maximum|initial) heap size)")),
            new Rule("R004", "依赖或插件版本冲突", "ERROR",
                    "在实例中调整手动依赖或移除冲突项，重新解析依赖并重新生成启动方案。",
                    compile("(Mod resolution failed|Incompatible mods|Duplicate mods|Conflicting mods|requires .* which is missing|依赖冲突|版本冲突|插件冲突)")),
            new Rule("R005", "文件缺失或校验不一致", "ERROR",
                    "重新生成锁定清单并下载缺失或不一致的文件，下载后请核对 SHA-256 校验值。",
                    compile("(checksum mismatch|sha ?1? ?mismatch|sha256 mismatch|Hash mismatch|FileNotFoundError|No such file or directory|文件不存在|文件校验失败|校验不一致)")),
            new Rule("R006", "配置或启动参数错误", "ERROR",
                    "检查 JVM 参数、程序参数、主类、内存与窗口配置是否合法，保存配置后重新生成启动方案。",
                    compile("(Unrecognized option|Unknown option|Invalid (value|argument|flag)|Invalid value for|Could not create the Java Virtual Machine|配置项.*(非法|不合法))")),
            new Rule("R007", "端口或文件句柄被占用", "WARN",
                    "更换端口，或关闭占用端口/文件句柄的程序后重试。",
                    compile("(Address already in use|port .* (is )?already in use|The process cannot access the file because it is being used)")),
            new Rule("R008", "日志中出现错误关键字", "WARN",
                    "请结合该行上下文或堆栈进一步排查；如果上方已有具体规则命中，请优先按具体建议处理。",
                    compile("(\\bERROR\\b|\\bFATAL\\b|Exception|\\bError\\b)")),
            new Rule("R009", "日志中出现警告信息", "WARN",
                    "关注警告是否与启动故障相关，必要时调整配置或依赖版本后重试。",
                    compile("(\\bWARN\\b|\\bWARNING\\b|WARN\\s*[:：])"))
    );

    private static Pattern compile(String regex) {
        return Pattern.compile(regex, Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    }

    public List<LogIssue> analyze(String text) {
        List<LogIssue> issues = new ArrayList<>();
        if (text == null || text.isEmpty()) {
            return issues;
        }
        String[] lines = text.split("\\r?\\n", -1);
        for (int i = 0; i < lines.length && issues.size() < MAX_ISSUES; i++) {
            String raw = lines[i];
            if (raw == null || raw.isBlank()) {
                continue;
            }
            String line = raw.length() > MAX_LINE_LENGTH ? raw.substring(0, MAX_LINE_LENGTH) + "…" : raw;
            for (Rule rule : RULES) {
                if (rule.pattern().matcher(raw).find()) {
                    LogIssue issue = new LogIssue();
                    issue.setLineNo(i + 1);
                    issue.setSeverity(rule.severity());
                    issue.setRuleCode(rule.code());
                    issue.setTitle(rule.title());
                    issue.setDetail(line.trim());
                    issue.setSuggestion(rule.suggestion());
                    issues.add(issue);
                    break;
                }
            }
        }
        return issues;
    }
}
