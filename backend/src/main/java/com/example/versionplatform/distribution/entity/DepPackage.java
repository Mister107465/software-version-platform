package com.example.versionplatform.distribution.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("dep_package")
public class DepPackage {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String namespace;
    private String name;
    private String displayName;
    private String category;
    private String description;
    private String homepage;
    private String license;
    private String status;
    private Long createdBy;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}

