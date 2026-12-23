package com.example.versionplatform.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Data
@Component
@ConfigurationProperties(prefix = "app")
public class AppProperties {

    private Jwt jwt = new Jwt();
    private Ticket ticket = new Ticket();
    private Storage storage = new Storage();
    private boolean seedDemo = true;
    private int logRetentionDays = 30;
    private String corsOrigins = "";

    @Data
    public static class Jwt {
        private String secret;
        private int accessTokenMinutes = 30;
        private int refreshTokenDays = 7;
    }

    @Data
    public static class Ticket {
        private String secret;
        private int expireSeconds = 300;
    }

    @Data
    public static class Storage {
        private String type = "local";
        private String localDir = "./data/storage";
        private Minio minio = new Minio();
    }

    @Data
    public static class Minio {
        private String endpoint;
        private String accessKey;
        private String secretKey;
        private String bucket;
    }
}
