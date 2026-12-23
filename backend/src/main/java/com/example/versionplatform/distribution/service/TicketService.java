package com.example.versionplatform.distribution.service;

import com.example.versionplatform.common.BusinessException;
import com.example.versionplatform.config.AppProperties;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.UUID;

/**
 * 短时效下载票据：payload.signature（HMAC-SHA256），无需入库即可校验。
 */
@Service
public class TicketService {

    public record TicketPayload(String fileType, Long fileId, long expiresAt, Long userId, Long instanceId) {
    }

    private final byte[] secret;
    private final AppProperties properties;

    public TicketService(AppProperties properties) {
        this.properties = properties;
        this.secret = properties.getTicket().getSecret().getBytes(StandardCharsets.UTF_8);
    }

    public String createToken(String fileType, Long fileId, Long instanceId, Long userId) {
        long exp = System.currentTimeMillis() / 1000 + properties.getTicket().getExpireSeconds();
        String raw = fileType + "|" + fileId + "|" + exp + "|" + (userId == null ? 0 : userId)
                + "|" + (instanceId == null ? 0 : instanceId) + "|" + UUID.randomUUID();
        Base64.Encoder encoder = Base64.getUrlEncoder().withoutPadding();
        String payload = encoder.encodeToString(raw.getBytes(StandardCharsets.UTF_8));
        String signature = encoder.encodeToString(hmac(payload));
        return payload + "." + signature;
    }

    public TicketPayload verify(String token) {
        if (token == null || token.isBlank() || !token.contains(".")) {
            throw BusinessException.forbidden("下载链接无效或已过期");
        }
        String[] parts = token.split("\\.", 2);
        try {
            String expected = Base64.getUrlEncoder().withoutPadding().encodeToString(hmac(parts[0]));
            if (!MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8), parts[1].getBytes(StandardCharsets.UTF_8))) {
                throw BusinessException.forbidden("下载链接无效或已过期");
            }
            String raw = new String(Base64.getUrlDecoder().decode(parts[0]), StandardCharsets.UTF_8);
            String[] fields = raw.split("\\|");
            if (fields.length < 5) {
                throw BusinessException.forbidden("下载链接无效或已过期");
            }
            long exp = Long.parseLong(fields[2]);
            if (exp < System.currentTimeMillis() / 1000) {
                throw BusinessException.forbidden("下载链接已过期，请重新申请");
            }
            Long userId = Long.parseLong(fields[3]) == 0 ? null : Long.parseLong(fields[3]);
            Long instanceId = Long.parseLong(fields[4]) == 0 ? null : Long.parseLong(fields[4]);
            return new TicketPayload(fields[0], Long.parseLong(fields[1]), exp, userId, instanceId);
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            throw BusinessException.forbidden("下载链接无效或已过期");
        }
    }

    public String downloadUrl(String token) {
        return "/api/v1/files/download?token=" + URLEncoder.encode(token, StandardCharsets.UTF_8);
    }

    public int expireSeconds() {
        return properties.getTicket().getExpireSeconds();
    }

    private byte[] hmac(String text) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret, "HmacSHA256"));
            return mac.doFinal(text.getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            throw new IllegalStateException("签名失败", e);
        }
    }
}

