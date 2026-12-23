package com.example.versionplatform.log.dto;

import java.time.LocalDateTime;
import java.util.List;

public final class LogDtos {

    private LogDtos() {
    }

    public record LogIssueVO(Long id, Integer lineNo, String severity, String ruleCode, String title,
                             String detail, String suggestion) {
    }

    public record LogFileVO(Long id, Long instanceId, Long userId, String logType, String fileName, long size,
                            String parseStatus, String parseMessage, LocalDateTime createdAt, long issueCount,
                            long errorCount, long warnCount) {
    }

    public record LogDetailVO(LogFileVO file, List<LogIssueVO> issues, String preview) {
    }
}
