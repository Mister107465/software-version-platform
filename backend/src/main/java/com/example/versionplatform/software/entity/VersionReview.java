package com.example.versionplatform.software.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("version_review")
public class VersionReview {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long versionId;
    private Long reviewerId;
    private String result;
    private String comment;
    private LocalDateTime createdAt;
}

