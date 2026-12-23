package com.example.versionplatform.distribution.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("download_record")
public class DownloadRecord {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String fileType;
    private Long fileId;
    private Long userId;
    private Long instanceId;
    private String ip;
    private String status;
    private LocalDateTime createdAt;
}

