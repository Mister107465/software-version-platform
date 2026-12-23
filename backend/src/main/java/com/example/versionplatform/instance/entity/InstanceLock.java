package com.example.versionplatform.instance.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("instance_lock")
public class InstanceLock {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long instanceId;
    private Long versionId;
    private String manifestJson;
    private String manifestHash;
    private String status;
    private LocalDateTime createdAt;
}

