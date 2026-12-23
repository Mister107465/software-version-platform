package com.example.versionplatform.software.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("app_software")
public class AppSoftware {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String code;
    private String name;
    private String summary;
    private String description;
    private String iconUrl;
    private String category;
    private String status;
    private Long createdBy;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}

