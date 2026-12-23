package com.example.versionplatform.distribution.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("dependency_relation")
public class DependencyRelation {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String ownerType;
    private Long ownerId;
    private Long targetPackageId;
    private Long targetVersionId;
    private String versionRange;
    @TableField("is_required")
    private Integer isRequired;
    private LocalDateTime createdAt;
}

