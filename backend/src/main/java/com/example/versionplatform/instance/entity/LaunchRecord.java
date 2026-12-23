package com.example.versionplatform.instance.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("launch_record")
public class LaunchRecord {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long instanceId;
    private Long userId;
    private String manifestHash;
    private String argsJson;
    private String commandText;
    private String precheckStatus;
    private String precheckJson;
    private LocalDateTime createdAt;
}

