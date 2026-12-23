package com.example.versionplatform.instance.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("instance_config_item")
public class InstanceConfigItem {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long instanceId;
    private String configKey;
    private String configValue;
    private String valueType;
    private Long updatedBy;
    private LocalDateTime updatedAt;
}

