package com.example.versionplatform.log.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("log_file")
public class LogFile {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long instanceId;
    private Long userId;
    private String logType;
    private String fileName;
    private String storageKey;
    private Long size;
    private String parseStatus;
    private String parseMessage;
    private LocalDateTime createdAt;
}

