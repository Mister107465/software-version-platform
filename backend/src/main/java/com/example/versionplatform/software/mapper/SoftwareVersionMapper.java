package com.example.versionplatform.software.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.versionplatform.software.entity.SoftwareVersion;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface SoftwareVersionMapper extends BaseMapper<SoftwareVersion> {
}

