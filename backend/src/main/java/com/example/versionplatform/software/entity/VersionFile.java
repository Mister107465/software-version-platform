package com.example.versionplatform.software.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("version_file")
public class VersionFile {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long versionId;
    private String fileName;
    private String storageKey;
    private Long size;
    private String sha256;
    private String sha1;
    private String md5;
    private String contentType;
    private Integer isPrimary;
    private LocalDateTime createdAt;
}

