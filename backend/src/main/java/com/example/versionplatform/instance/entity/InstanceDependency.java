package com.example.versionplatform.instance.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("instance_dependency")
public class InstanceDependency {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long instanceId;
    private Long packageId;
    private Long depVersionId;
    private String source;
    private Integer enabled;
    private LocalDateTime createdAt;
}

