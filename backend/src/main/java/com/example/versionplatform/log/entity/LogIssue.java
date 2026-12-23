package com.example.versionplatform.log.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

@Data
@TableName("log_issue")
public class LogIssue {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long logId;
    private Integer lineNo;
    private String severity;
    private String ruleCode;
    private String title;
    private String detail;
    private String suggestion;
}

