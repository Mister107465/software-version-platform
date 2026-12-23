package com.example.versionplatform.distribution.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("dist_source")
public class DistSource {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String name;
    private String type;
    private String baseUrl;
    private String bucket;
    private Integer priority;
    private String status;
    private LocalDateTime lastHealthAt;
    private Integer lastHealthOk;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}

