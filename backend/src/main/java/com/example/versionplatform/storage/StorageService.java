package com.example.versionplatform.storage;

import java.io.InputStream;

/**
 * 对象存储抽象：开发用本地文件系统，生产用 MinIO。
 */
public interface StorageService {

    void put(String key, byte[] content, String contentType);

    InputStream getStream(String key);

    boolean exists(String key);

    long size(String key);

    void delete(String key);

    /**
     * 若存储后端支持直连预签名地址则返回地址，否则返回 null（由后端代理流式下载）。
     */
    String presignedGetUrl(String key, String downloadName, int expireSeconds);

    String backendType();
}

