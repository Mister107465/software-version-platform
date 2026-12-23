package com.example.versionplatform.common;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;

public final class HashUtil {

    private HashUtil() {
    }

    public static String sha256(byte[] data) {
        return digest("SHA-256", data);
    }

    public static String sha1(byte[] data) {
        return digest("SHA-1", data);
    }

    public static String md5(byte[] data) {
        return digest("MD5", data);
    }

    public static String sha256(String text) {
        return sha256(text.getBytes(StandardCharsets.UTF_8));
    }

    private static String digest(String algorithm, byte[] data) {
        try {
            MessageDigest digest = MessageDigest.getInstance(algorithm);
            return HexFormat.of().formatHex(digest.digest(data));
        } catch (Exception e) {
            throw new IllegalStateException("无法计算摘要: " + algorithm, e);
        }
    }

    public static String sanitizeFileName(String original) {
        if (original == null) {
            return "file";
        }
        String name = original.replace('\\', '/');
        int slash = name.lastIndexOf('/');
        if (slash >= 0) {
            name = name.substring(slash + 1);
        }
        name = name.replaceAll("[^\\p{L}\\p{N}._-]", "_");
        if (name.isBlank()) {
            name = "file";
        }
        return name.length() > 120 ? name.substring(name.length() - 120) : name;
    }
}

