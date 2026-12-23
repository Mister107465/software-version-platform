package com.example.versionplatform.distribution.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("dep_conflict")
public class DepConflict {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long packageAId;
    private Long packageBId;
    private String versionRangeA;
    private String versionRangeB;
    private String level;
    private String reason;
    private Integer enabled;
    private LocalDateTime createdAt;
}

