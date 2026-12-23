package com.example.versionplatform.log.service;

import com.example.versionplatform.log.entity.LogIssue;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

class LogRuleEngineTest {

    private final LogRuleEngine engine = new LogRuleEngine();

    private static final String BROKEN_LOG = String.join("\n",
            "[12:00:01 INFO] starting",
            "[12:00:02 ERROR] java.lang.UnsupportedClassVersionError: Launcher has been compiled by a more recent version",
            "[12:00:03 WARN] Mod resolution failed: org.yunfan:world-edit@0.5.0 requires org.yunfan:core-lib >=1.2.0 <2.0.0, but 2.0.0 was found",
            "[12:00:03 ERROR] java.lang.OutOfMemoryError: Java heap space",
            "[12:00:04 ERROR] java.lang.NoClassDefFoundError: org/yunfan/core/EventBus",
            "[12:00:05 ERROR] Hash mismatch for libraries/core-lib-1.3.0.jar",
            "[12:00:06 ERROR] Unrecognized option: -XX:+UseMagicGC",
            "[12:00:07 WARN] Address already in use: port 25565",
            "[12:00:08 INFO] 正常信息行");

    @Test
    void identifiesAllKnownFailurePatternsWithLineNumbers() {
        List<LogIssue> issues = engine.analyze(BROKEN_LOG);
        assertThat(issues).hasSize(7);
        assertThat(issues).extracting(LogIssue::getRuleCode)
                .containsExactly("R001", "R004", "R003", "R002", "R005", "R006", "R007");
        assertThat(issues).extracting(LogIssue::getLineNo)
                .containsExactly(2, 3, 4, 5, 6, 7, 8);
        assertThat(issues.stream().filter(i -> "ERROR".equals(i.getSeverity())).count()).isEqualTo(6);
        assertThat(issues.stream().filter(i -> "WARN".equals(i.getSeverity())).count()).isEqualTo(1);
        assertThat(issues).allSatisfy(issue -> {
            assertThat(issue.getTitle()).isNotBlank();
            assertThat(issue.getSuggestion()).isNotBlank();
            assertThat(issue.getDetail()).isNotBlank();
        });
        assertThat(issues.get(2).getSuggestion()).contains("最大内存");
    }

    @Test
    void cleanLogHasNoIssues() {
        String clean = String.join("\n",
                "[12:00:01 INFO] starting",
                "[12:00:01 INFO] Java runtime 17.0.1 detected",
                "[12:00:02 INFO] Locked dependencies verified: 3 ok",
                "[12:00:03 INFO] Startup completed in 2.4s");
        assertThat(engine.analyze(clean)).isEmpty();
        assertThat(engine.analyze("")).isEmpty();
        assertThat(engine.analyze(null)).isEmpty();
    }

    @Test
    void genericErrorAndWarningFallback() {
        List<LogIssue> issues = engine.analyze("INFO ok\nERROR something odd happened\nWARN low disk space");
        assertThat(issues).hasSize(2);
        assertThat(issues).extracting(LogIssue::getRuleCode).containsExactly("R008", "R009");
        assertThat(issues).allMatch(i -> "WARN".equals(i.getSeverity()));
    }

    @Test
    void issueCountIsCapped() {
        String many = java.util.stream.IntStream.range(0, 260).mapToObj(i -> "ERROR line " + i).collect(Collectors.joining("\n"));
        assertThat(engine.analyze(many)).hasSize(200);
    }
}
