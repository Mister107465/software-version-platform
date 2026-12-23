package com.example.versionplatform.distribution.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("dep_file")
public class DepFile {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long depVersionId;
    private String fileName;
    private String storageKey;
    private Long size;
    private String sha256;
    private String sha1;
    private String md5;
    private String contentType;
    private LocalDateTime createdAt;
}

