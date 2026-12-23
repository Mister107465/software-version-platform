package com.example.versionplatform;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuthRbacIntegrationTest {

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

    private String bearer(JsonNode authData) {
        return "Bearer " + authData.get("accessToken").asText();
    }

    private JsonNode login(String username, String password) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("username", username);
        body.put("password", password);
        JsonNode result = jsonCall(200, post("/api/v1/auth/login"), body);
        assertThat(result.get("code").asInt()).isZero();
        return result.get("data");
    }

    @Test
    void adminLoginReturnsRolesPermissionsAndProfile() throws Exception {
        JsonNode admin = login("admin", "Admin@123456");
        assertThat(admin.get("tokenType").asText()).isEqualTo("Bearer");
        assertThat(admin.get("accessToken").asText()).isNotBlank();
        assertThat(admin.get("refreshToken").asText()).isNotBlank();
        assertThat(admin.get("expiresIn").asLong()).isEqualTo(1800);
        JsonNode user = admin.get("user");
        assertThat(user.get("username").asText()).isEqualTo("admin");
        assertThat(user.get("roles").toString()).contains("ADMIN");
        assertThat(user.get("permissions").size()).isGreaterThanOrEqualTo(12);

        JsonNode me = call(200, get("/api/v1/auth/me").header("Authorization", bearer(admin)));
        assertThat(me.at("/data/username").asText()).isEqualTo("admin");
        assertThat(me.at("/data/passwordHash").isMissingNode()).isTrue();
    }

    @Test
    void registerCreatesNormalUserAndCannotAccessAdminApis() throws Exception {
        String username = "it_" + System.currentTimeMillis();
        Map<String, Object> register = new LinkedHashMap<>();
        register.put("username", username);
        register.put("password", "Test@123456");
        register.put("nickname", "集成测试用户");
        register.put("email", username + "@example.com");
        JsonNode registered = jsonCall(200, post("/api/v1/auth/register"), register);
        assertThat(registered.at("/data/roles/0").asText()).isEqualTo("USER");

        // 重复用户名
        JsonNode duplicate = jsonCall(409, post("/api/v1/auth/register"), register);
        assertThat(duplicate.get("code").asInt()).isEqualTo(409);

        JsonNode user = login(username, "Test@123456");
        String token = bearer(user);
        assertThat(user.at("/user/roles/0").asText()).isEqualTo("USER");

        assertThat(call(403, get("/api/v1/admin/users").header("Authorization", token)).get("code").asInt()).isEqualTo(403);
        Map<String, Object> software = new LinkedHashMap<>();
        software.put("code", "hack-" + System.currentTimeMillis());
        software.put("name", "越权创建");
        JsonNode forbidden = jsonCall(403, post("/api/v1/admin/softwares").header("Authorization", token), software);
        assertThat(forbidden.get("code").asInt()).isEqualTo(403);
        // 未登录访问受保护接口返回 401
        assertThat(call(401, get("/api/v1/instances")).get("code").asInt()).isEqualTo(401);
    }

    @Test
    void roleBoundariesForPublisherReviewerAndAdmin() throws Exception {
        JsonNode publisher = login("publisher", "Publisher@123");
        JsonNode reviewer = login("reviewer", "Reviewer@123");
        JsonNode admin = login("admin", "Admin@123456");

        // 发布者可以读取管理端软件列表，但不能审核（没有审核权限的发布者调用审核接口 403）
        JsonNode list = call(200, get("/api/v1/admin/softwares").header("Authorization", bearer(publisher)));
        assertThat(list.get("data").size()).isGreaterThanOrEqualTo(2);
        Map<String, Object> review = new LinkedHashMap<>();
        review.put("approved", true);
        review.put("comment", "publisher should not review");
        JsonNode deniedReview = jsonCall(403, post("/api/v1/admin/versions/1/review").header("Authorization", bearer(publisher)), review);
        assertThat(deniedReview.get("code").asInt()).isEqualTo(403);

        // 审核员不能管理用户与角色
        assertThat(call(403, get("/api/v1/admin/users").header("Authorization", bearer(reviewer))).get("code").asInt()).isEqualTo(403);
        JsonNode deniedRole = jsonCall(403, post("/api/v1/admin/roles").header("Authorization", bearer(reviewer)),
                Map.of("code", "HACK_ROLE", "name", "越权角色"));
        assertThat(deniedRole.get("code").asInt()).isEqualTo(403);

        // 管理员不能停用自己
        long adminId = admin.at("/user/id").asLong();
        Map<String, Object> disable = Map.of("status", "DISABLED");
        JsonNode selfDisable = jsonCall(400, patch("/api/v1/admin/users/" + adminId + "/status").header("Authorization", bearer(admin)), disable);
        assertThat(selfDisable.get("code").asInt()).isEqualTo(400);

        // 审核员可以访问概览统计
        JsonNode stats = call(200, get("/api/v1/admin/dashboard/stats").header("Authorization", bearer(reviewer)));
        assertThat(stats.get("data").has("downloadsTrend")).isTrue();
    }

    @Test
    void refreshTokenRotationAndLogout() throws Exception {
        JsonNode user = login("user", "User@123456");
        String oldRefresh = user.get("refreshToken").asText();
        Map<String, Object> body = Map.of("refreshToken", oldRefresh);
        JsonNode refreshed = jsonCall(200, post("/api/v1/auth/refresh"), body);
        assertThat(refreshed.at("/data/accessToken").asText()).isNotBlank();
        String newRefresh = refreshed.at("/data/refreshToken").asText();
        assertThat(newRefresh).isNotEqualTo(oldRefresh);

        // 旧 refresh token 轮换后立即失效
        JsonNode reuse = jsonCall(401, post("/api/v1/auth/refresh"), body);
        assertThat(reuse.get("code").asInt()).isEqualTo(401);

        // 退出登录后新 refresh token 也失效
        jsonCall(200, post("/api/v1/auth/logout"), Map.of("refreshToken", newRefresh));
        JsonNode afterLogout = jsonCall(401, post("/api/v1/auth/refresh"), Map.of("refreshToken", newRefresh));
        assertThat(afterLogout.get("code").asInt()).isEqualTo(401);
    }
}
