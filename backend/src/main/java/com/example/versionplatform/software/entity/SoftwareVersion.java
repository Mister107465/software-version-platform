package com.example.versionplatform.software.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.Version;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@TableName("software_version")
public class SoftwareVersion {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long softwareId;
    private String versionNo;
    private String channel;
    private String status;
    private String releaseNotes;
    private LocalDate releaseDate;
    private LocalDateTime publishedAt;
    private Long publishedBy;
    private Long createdBy;
    private Long updatedBy;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    @Version
    private Integer lockVersion;
}

