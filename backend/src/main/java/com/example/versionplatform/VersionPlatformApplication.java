package com.example.versionplatform;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class VersionPlatformApplication {

    public static void main(String[] args) {
        SpringApplication.run(VersionPlatformApplication.class, args);
    }
}
