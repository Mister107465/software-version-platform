package com.example.versionplatform;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PlatformFlowIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    private JsonNode call(int expectedStatus, MockHttpServletRequestBuilder builder) throws Exception {
        MvcResult result = mockMvc.perform(builder).andReturn();
        MockHttpServletResponse response = result.getResponse();
        String body = response.getContentAsString(StandardCharsets.UTF_8);
        assertThat(response.getStatus()).as("HTTP status, body=%s", body).isEqualTo(expectedStatus);
        return objectMapper.readTree(body);
    }

    private JsonNode jsonCall(int expectedStatus, MockHttpServletRequestBuilder builder, Object body) throws Exception {
        return call(expectedStatus, builder.contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsString(body)));
    }

    private JsonNode login(String username, String password) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("username", username);
        body.put("password", password);
        return jsonCall(200, post("/api/v1/auth/login"), body).get("data");
    }

    private String bearer(JsonNode auth) {
        return "Bearer " + auth.get("accessToken").asText();
    }

    private JsonNode find(JsonNode array, String field, String value) {
        for (JsonNode node : array) {
            if (node.has(field) && value.equals(node.get(field).asText())) {
                return node;
            }
        }
        throw new AssertionError("未找到 " + field + "=" + value + "，数组内容: " + array);
    }

    private boolean hasIssueCode(JsonNode issues, String code) {
        for (JsonNode issue : issues) {
            if (code.equals(issue.get("code").asText())) {
                return true;
            }
        }
        return false;
    }

    private String resolveVersion(JsonNode resolved, String packageName) {
        return find(resolved, "packageName", packageName).get("version").asText();
    }

    @Test
    void fullPlatformFlowFromResolutionToLaunchLogsAndDashboard() throws Exception {
        JsonNode userAuth = login("user", "User@123456");
        JsonNode adminAuth = login("admin", "Admin@123456");
        JsonNode reviewerAuth = login("reviewer", "Reviewer@123");
        String userToken = bearer(userAuth);
        String adminToken = bearer(adminAuth);
        String reviewerToken = bearer(reviewerAuth);
        String unique = String.valueOf(System.currentTimeMillis());

        // ---------- 公开目录与依赖解析 ----------
        JsonNode softwares = call(200, get("/api/v1/softwares")).get("data");
        assertThat(softwares.size()).isGreaterThanOrEqualTo(2);
        JsonNode dream = find(softwares, "code", "dream-client");
        long softwareId = dream.get("id").asLong();
        JsonNode versions = call(200, get("/api/v1/softwares/" + softwareId + "/versions")).get("data");
        long v10Id = find(versions, "versionNo", "1.0.0").get("id").asLong();
        long v11Id = find(versions, "versionNo", "1.1.0-beta.1").get("id").asLong();

        JsonNode preview10 = jsonCall(200, post("/api/v1/resolution/preview").header("Authorization", userToken),
                Map.of("versionId", v10Id)).get("data");
        assertThat(preview10.get("success").asBoolean()).isTrue();
        assertThat(preview10.get("resolved").size()).isEqualTo(3);
        assertThat(resolveVersion(preview10.get("resolved"), "jvm-runtime")).isEqualTo("17.0.1");
        assertThat(resolveVersion(preview10.get("resolved"), "core-lib")).isEqualTo("1.3.0");
        assertThat(resolveVersion(preview10.get("resolved"), "world-edit")).isEqualTo("0.5.0");
        assertThat(find(preview10.get("suggestions"), "packageName", "ui-kit").get("version").asText()).isEqualTo("1.1.0");
        assertThat(preview10.get("constraintTrace").size()).isGreaterThanOrEqualTo(3);

        JsonNode preview11 = jsonCall(200, post("/api/v1/resolution/preview").header("Authorization", userToken),
                Map.of("versionId", v11Id)).get("data");
        assertThat(preview11.get("success").asBoolean()).isTrue();
        assertThat(preview11.get("resolved").size()).isEqualTo(3);
        assertThat(resolveVersion(preview11.get("resolved"), "core-lib")).isEqualTo("2.0.0");
        assertThat(find(preview11.get("suggestions"), "packageName", "audio-pack").get("version").asText()).isEqualTo("1.0.0");

        JsonNode audioPkg = find(call(200, get("/api/v1/dep-packages").param("keyword", "audio-pack")).at("/data/records"), "name", "audio-pack");
        long audioPkgId = audioPkg.get("id").asLong();
        long audioVId = find(call(200, get("/api/v1/dep-packages/" + audioPkgId)).at("/data/versions"), "version", "1.0.0").get("id").asLong();
        JsonNode uiPkg = find(call(200, get("/api/v1/dep-packages").param("keyword", "ui-kit")).at("/data/records"), "name", "ui-kit");
        long uiPkgId = uiPkg.get("id").asLong();
        long uiVId = find(call(200, get("/api/v1/dep-packages/" + uiPkgId)).at("/data/versions"), "version", "1.1.0").get("id").asLong();

        // 不兼容规则命中
        Map<String, Object> manualAudio = Map.of("versionId", v10Id,
                "manualDependencies", List.of(Map.of("packageId", audioPkgId, "versionId", audioVId)));
        JsonNode conflictPreview = jsonCall(200, post("/api/v1/resolution/preview").header("Authorization", userToken), manualAudio).get("data");
        assertThat(conflictPreview.get("success").asBoolean()).isFalse();
        assertThat(hasIssueCode(conflictPreview.get("issues"), "CONFLICT")).isTrue();
        assertThat(conflictPreview.get("resolved").size()).isZero();

        // 同一依赖包多来源约束无解
        JsonNode legacyPkg = find(call(200, get("/api/v1/dep-packages").param("keyword", "legacy-bridge")).at("/data/records"), "name", "legacy-bridge");
        long legacyVId = find(call(200, get("/api/v1/dep-packages/" + legacyPkg.get("id").asLong())).at("/data/versions"), "version", "1.0.0").get("id").asLong();
        Map<String, Object> manualLegacy = Map.of("versionId", v10Id,
                "manualDependencies", List.of(Map.of("packageId", legacyPkg.get("id").asLong(), "versionId", legacyVId)));
        JsonNode noSolution = jsonCall(200, post("/api/v1/resolution/preview").header("Authorization", userToken), manualLegacy).get("data");
        assertThat(noSolution.get("success").asBoolean()).isFalse();
        assertThat(hasIssueCode(noSolution.get("issues"), "NO_SOLUTION")).isTrue();
        assertThat(noSolution.get("issues").toString()).contains("^2.0.0").contains(">=1.2.0 <2.0.0").contains("^1.2.0");

        // ---------- 实例创建、配置、预检与启动编排 ----------
        Map<String, Object> createBody = new LinkedHashMap<>();
        createBody.put("name", "集成测试实例-" + unique);
        createBody.put("softwareId", softwareId);
        createBody.put("versionId", v10Id);
        createBody.put("description", "自动化测试创建");
        JsonNode created = jsonCall(200, post("/api/v1/instances").header("Authorization", userToken), createBody).get("data");
        long instanceId = created.get("id").asLong();
        assertThat(created.get("lockStatus").asText()).isEqualTo("VALID");
        assertThat(created.get("resolution").get("resolved").size()).isEqualTo(3);
        String lockHash = created.get("lockHash").asText();

        JsonNode configList = call(200, get("/api/v1/instances/" + instanceId + "/config").header("Authorization", userToken)).get("data");
        assertThat(find(configList, "key", "maxMemoryMb").get("value").asText()).isEqualTo("2048");
        assertThat(find(configList, "key", "mainClass").get("value").asText()).isEqualTo("com.yunfan.Launcher");

        JsonNode badRange = jsonCall(400, put("/api/v1/instances/" + instanceId + "/config").header("Authorization", userToken),
                Map.of("maxMemoryMb", "100"));
        assertThat(badRange.get("message").asText()).contains("最大内存");
        JsonNode badRelation = jsonCall(400, put("/api/v1/instances/" + instanceId + "/config").header("Authorization", userToken),
                Map.of("maxMemoryMb", "1024", "minMemoryMb", "2048"));
        assertThat(badRelation.get("message").asText()).contains("不能小于");
        JsonNode badMainClass = jsonCall(400, put("/api/v1/instances/" + instanceId + "/config").header("Authorization", userToken),
                Map.of("mainClass", "bad class name!"));
        assertThat(badMainClass.get("message").asText()).contains("主类");

        Map<String, Object> configBody = new LinkedHashMap<>();
        configBody.put("maxMemoryMb", "3072");
        configBody.put("minMemoryMb", "512");
        configBody.put("jvmArgs", "-XX:+UseG1GC -Dfile.encoding=UTF-8");
        configBody.put("programArgs", "--demo \"hello world\"");
        configBody.put("fullscreen", "true");
        JsonNode savedConfig = jsonCall(200, put("/api/v1/instances/" + instanceId + "/config").header("Authorization", userToken), configBody).get("data");
        assertThat(find(savedConfig, "key", "maxMemoryMb").get("value").asText()).isEqualTo("3072");
        assertThat(find(savedConfig, "key", "maxMemoryMb").get("overridden").asBoolean()).isTrue();
        assertThat(find(savedConfig, "key", "language").get("overridden").asBoolean()).isFalse();

        JsonNode precheck = jsonCall(200, post("/api/v1/instances/" + instanceId + "/launch/precheck").header("Authorization", userToken), Map.of()).get("data");
        assertThat(precheck.get("status").asText()).isEqualTo("PASS");
        assertThat(precheck.get("passed").asBoolean()).isTrue();
        assertThat(precheck.get("items").size()).isGreaterThanOrEqualTo(7);

        JsonNode launch = jsonCall(200, post("/api/v1/instances/" + instanceId + "/launch").header("Authorization", userToken), Map.of()).get("data");
        long launchRecordId = launch.get("id").asLong();
        assertThat(launch.get("precheckStatus").asText()).isEqualTo("PASS");
        assertThat(launch.get("commandText").asText())
                .contains("-Xmx3072m", "world-edit-0.5.0.jar", "'hello world'", "com.yunfan.Launcher", "${INSTANCE_DIR}");
        assertThat(launch.at("/manifest/files").size()).isEqualTo(4);
        assertThat(launch.at("/manifest/classpathOrder").size()).isEqualTo(4);
        assertThat(launch.at("/manifest/classpathOrder/3").asText()).contains("client/dream-client-1.0.0.jar");
        assertThat(launch.at("/manifest/verifiedManifestHash").asText()).isEqualTo(lockHash);

        // 导出 JSON 与 Shell 模板
        MvcResult exportJsonRes = mockMvc.perform(get("/api/v1/launch-records/" + launchRecordId + "/export")
                .param("format", "json").header("Authorization", userToken)).andReturn();
        assertThat(exportJsonRes.getResponse().getStatus()).isEqualTo(200);
        assertThat(exportJsonRes.getResponse().getHeader("Content-Disposition")).contains("launch-plan-");
        JsonNode exportedManifest = objectMapper.readTree(exportJsonRes.getResponse().getContentAsString(StandardCharsets.UTF_8));
        assertThat(exportedManifest.get("mainClass").asText()).isEqualTo("com.yunfan.Launcher");
        assertThat(exportedManifest.get("files").size()).isEqualTo(4);
        MvcResult exportShRes = mockMvc.perform(get("/api/v1/launch-records/" + launchRecordId + "/export")
                .param("format", "sh").header("Authorization", userToken)).andReturn();
        assertThat(exportShRes.getResponse().getStatus()).isEqualTo(200);
        String script = exportShRes.getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(script).startsWith("#!/usr/bin/env bash").contains("java -Xms512m -Xmx3072m").contains("world-edit-0.5.0.jar");

        // ---------- 手动依赖：冲突回滚、成功添加与移除 ----------
        JsonNode addConflict = jsonCall(409, post("/api/v1/instances/" + instanceId + "/dependencies").header("Authorization", userToken),
                Map.of("packageId", audioPkgId, "versionId", audioVId));
        assertThat(addConflict.get("code").asInt()).isEqualTo(409);
        assertThat(addConflict.at("/data/success").asBoolean()).isFalse();
        assertThat(hasIssueCode(addConflict.at("/data/issues"), "CONFLICT")).isTrue();
        JsonNode afterConflict = call(200, get("/api/v1/instances/" + instanceId).header("Authorization", userToken)).get("data");
        assertThat(afterConflict.get("lockHash").asText()).isEqualTo(lockHash);
        assertThat(afterConflict.at("/resolution/resolved").size()).isEqualTo(3);

        JsonNode added = jsonCall(200, post("/api/v1/instances/" + instanceId + "/dependencies").header("Authorization", userToken),
                Map.of("packageId", uiPkgId, "versionId", uiVId)).get("data");
        assertThat(added.at("/resolution/resolved").size()).isEqualTo(4);
        JsonNode uiDep = find(added.at("/resolution/resolved"), "packageName", "ui-kit");
        assertThat(uiDep.get("manual").asBoolean()).isTrue();
        assertThat(uiDep.get("version").asText()).isEqualTo("1.1.0");
        assertThat(added.get("lockHash").asText()).isNotEqualTo(lockHash);

        JsonNode removed = call(200, delete("/api/v1/instances/" + instanceId + "/dependencies/" + uiPkgId).header("Authorization", userToken)).get("data");
        assertThat(removed.at("/resolution/resolved").size()).isEqualTo(3);
        assertThat(removed.at("/resolution/resolved").toString()).doesNotContain("\"manual\":true");
        assertThat(removed.get("lockHash").asText()).isEqualTo(lockHash);

        // ---------- 切换版本、复制、删除与权限 ----------
        JsonNode switched = jsonCall(200, put("/api/v1/instances/" + instanceId + "/version").header("Authorization", userToken),
                Map.of("versionId", v11Id)).get("data");
        assertThat(switched.get("versionNo").asText()).isEqualTo("1.1.0-beta.1");
        assertThat(switched.get("lockStatus").asText()).isEqualTo("VALID");
        assertThat(resolveVersion(switched.at("/resolution/resolved"), "core-lib")).isEqualTo("2.0.0");

        JsonNode manifest = call(200, get("/api/v1/downloads/manifest").param("instanceId", String.valueOf(instanceId)).header("Authorization", userToken)).get("data");
        assertThat(manifest.get("files").size()).isEqualTo(4);
        assertThat(manifest.get("files").toString()).contains("/api/v1/files/download?token=").contains("client/dream-client-1.1.0-beta.1.jar");

        JsonNode copied = jsonCall(200, post("/api/v1/instances/" + instanceId + "/copy").header("Authorization", userToken), Map.of()).get("data");
        long copyId = copied.get("id").asLong();
        assertThat(copied.get("name").asText()).endsWith("-副本");
        assertThat(jsonCall(200, delete("/api/v1/instances/" + copyId).header("Authorization", userToken), Map.of()).get("code").asInt()).isZero();
        assertThat(call(404, get("/api/v1/instances/" + copyId).header("Authorization", userToken)).get("code").asInt()).isEqualTo(404);

        JsonNode reviewerDenied = call(403, get("/api/v1/instances/" + instanceId).header("Authorization", reviewerToken));
        assertThat(reviewerDenied.get("code").asInt()).isEqualTo(403);
        JsonNode ownerDenied = call(403, post("/api/v1/instances/" + instanceId + "/launch").header("Authorization", reviewerToken).contentType(MediaType.APPLICATION_JSON).content("{}"));
        assertThat(ownerDenied.get("code").asInt()).isEqualTo(403);

        // ---------- 日志上传、诊断、权限与清理 ----------
        String brokenLog = String.join("\n",
                "[12:00:01 INFO] starting",
                "[12:00:02 ERROR] java.lang.UnsupportedClassVersionError: Launcher has been compiled by a more recent version",
                "[12:00:03 WARN] Mod resolution failed: org.yunfan:world-edit@0.5.0 requires org.yunfan:core-lib >=1.2.0 <2.0.0, but 2.0.0 was found",
                "[12:00:03 ERROR] java.lang.OutOfMemoryError: Java heap space",
                "[12:00:04 ERROR] java.lang.NoClassDefFoundError: org/yunfan/core/EventBus",
                "[12:00:05 ERROR] Hash mismatch for libraries/core-lib-1.3.0.jar",
                "[12:00:06 ERROR] Unrecognized option: -XX:+UseMagicGC",
                "[12:00:07 WARN] Address already in use: port 25565",
                "[12:00:08 INFO] 正常信息行");
        MockMultipartFile logPart = new MockMultipartFile("file", "broken-it.log", "text/plain", brokenLog.getBytes(StandardCharsets.UTF_8));
        MvcResult uploadRes = mockMvc.perform(multipart("/api/v1/instances/" + instanceId + "/logs").file(logPart)
                .header("Authorization", userToken)).andReturn();
        assertThat(uploadRes.getResponse().getStatus()).isEqualTo(200);
        JsonNode uploaded = objectMapper.readTree(uploadRes.getResponse().getContentAsString(StandardCharsets.UTF_8)).get("data");
        long logId = uploaded.at("/file/id").asLong();
        assertThat(uploaded.at("/file/parseStatus").asText()).isEqualTo("DONE");
        assertThat(uploaded.get("issues").size()).isEqualTo(7);
        assertThat(uploaded.get("issues").toString())
                .contains("R001", "R002", "R003", "R004", "R005", "R006", "R007");
        assertThat(uploaded.at("/file/errorCount").asLong()).isEqualTo(6);
        assertThat(uploaded.at("/file/warnCount").asLong()).isEqualTo(1);
        assertThat(uploaded.get("preview").asText()).contains("OutOfMemoryError");

        JsonNode logList = call(200, get("/api/v1/instances/" + instanceId + "/logs").header("Authorization", userToken)).get("data");
        assertThat(logList.size()).isGreaterThanOrEqualTo(2);
        assertThat(logList.toString()).contains("USER_UPLOAD").contains("PRECHECK");
        assertThat(call(403, get("/api/v1/logs/" + logId).header("Authorization", reviewerToken)).get("code").asInt()).isEqualTo(403);
        assertThat(jsonCall(200, delete("/api/v1/logs/" + logId).header("Authorization", userToken), Map.of()).get("code").asInt()).isZero();
        assertThat(call(404, get("/api/v1/logs/" + logId).header("Authorization", userToken)).get("code").asInt()).isEqualTo(404);

        // ---------- 概览统计与审计 ----------
        JsonNode stats = call(200, get("/api/v1/admin/dashboard/stats").header("Authorization", adminToken)).get("data");
        assertThat(stats.get("softwareCount").asLong()).isGreaterThanOrEqualTo(2);
        assertThat(stats.get("depPackageCount").asLong()).isGreaterThanOrEqualTo(6);
        assertThat(stats.get("downloadsTrend").size()).isEqualTo(7);
        assertThat(stats.get("topDownloads").isArray()).isTrue();
        JsonNode audits = call(200, get("/api/v1/admin/audit-logs").param("pageSize", "50").header("Authorization", adminToken)).get("data");
        assertThat(audits.get("total").asLong()).isGreaterThan(0);
        assertThat(audits.get("records").toString()).contains("instance").contains("launch");
    }
}
