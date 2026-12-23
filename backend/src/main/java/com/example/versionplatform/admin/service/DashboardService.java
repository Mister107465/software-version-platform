package com.example.versionplatform.admin.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.versionplatform.admin.dto.DashboardVO;
import com.example.versionplatform.admin.dto.DashboardVO.TopDownload;
import com.example.versionplatform.admin.dto.DashboardVO.TrendPoint;
import com.example.versionplatform.distribution.entity.DepFile;
import com.example.versionplatform.distribution.entity.DownloadRecord;
import com.example.versionplatform.distribution.mapper.DepFileMapper;
import com.example.versionplatform.distribution.mapper.DepPackageMapper;
import com.example.versionplatform.distribution.mapper.DepVersionMapper;
import com.example.versionplatform.distribution.mapper.DownloadRecordMapper;
import com.example.versionplatform.instance.mapper.InstanceMapper;
import com.example.versionplatform.log.mapper.LogFileMapper;
import com.example.versionplatform.software.entity.VersionFile;
import com.example.versionplatform.software.mapper.AppSoftwareMapper;
import com.example.versionplatform.software.mapper.SoftwareVersionMapper;
import com.example.versionplatform.software.mapper.VersionFileMapper;
import com.example.versionplatform.system.mapper.SysUserMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class DashboardService {

    private final AppSoftwareMapper softwareMapper;
    private final SoftwareVersionMapper versionMapper;
    private final VersionFileMapper versionFileMapper;
    private final DepPackageMapper depPackageMapper;
    private final DepVersionMapper depVersionMapper;
    private final DepFileMapper depFileMapper;
    private final SysUserMapper userMapper;
    private final InstanceMapper instanceMapper;
    private final DownloadRecordMapper downloadRecordMapper;
    private final LogFileMapper logFileMapper;

    public DashboardVO stats() {
        long softwareCount = nz(softwareMapper.selectCount(null));
        long releasedVersionCount = nz(versionMapper.selectCount(new LambdaQueryWrapper<com.example.versionplatform.software.entity.SoftwareVersion>()
                .eq(com.example.versionplatform.software.entity.SoftwareVersion::getStatus, "RELEASED")));
        long depPackageCount = nz(depPackageMapper.selectCount(null));
        long releasedDepVersionCount = nz(depVersionMapper.selectCount(new LambdaQueryWrapper<com.example.versionplatform.distribution.entity.DepVersion>()
                .eq(com.example.versionplatform.distribution.entity.DepVersion::getStatus, "RELEASED")));
        long userCount = nz(userMapper.selectCount(new LambdaQueryWrapper<com.example.versionplatform.system.entity.SysUser>()
                .eq(com.example.versionplatform.system.entity.SysUser::getDeleted, 0)));
        long instanceCount = nz(instanceMapper.selectCount(new LambdaQueryWrapper<com.example.versionplatform.instance.entity.Instance>()
                .eq(com.example.versionplatform.instance.entity.Instance::getDeleted, 0)));
        List<DownloadRecord> allDownloads = downloadRecordMapper.selectList(new LambdaQueryWrapper<DownloadRecord>()
                .eq(DownloadRecord::getStatus, "SUCCESS"));
        long logCount = nz(logFileMapper.selectCount(null));

        LocalDate today = LocalDate.now();
        Map<LocalDate, Long> trendMap = new LinkedHashMap<>();
        for (int i = 6; i >= 0; i--) {
            trendMap.put(today.minusDays(i), 0L);
        }
        DateTimeFormatter fmt = DateTimeFormatter.ISO_LOCAL_DATE;
        List<TrendPoint> trend = new ArrayList<>();
        Map<String, Long> topMap = new LinkedHashMap<>();
        for (DownloadRecord record : allDownloads) {
            if (record.getCreatedAt() != null) {
                LocalDate day = record.getCreatedAt().toLocalDate();
                if (trendMap.containsKey(day)) {
                    trendMap.put(day, trendMap.get(day) + 1);
                }
            }
            String key = record.getFileType() + ":" + record.getFileId();
            topMap.merge(key, 1L, Long::sum);
        }
        for (Map.Entry<LocalDate, Long> entry : trendMap.entrySet()) {
            trend.add(new TrendPoint(entry.getKey().format(fmt), entry.getValue()));
        }
        List<TopDownload> top = topMap.entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue(Comparator.reverseOrder()))
                .limit(6)
                .map(e -> {
                    String[] parts = e.getKey().split(":");
                    String fileType = parts[0];
                    Long fileId = Long.parseLong(parts[1]);
                    return new TopDownload(fileType, fileId, fileName(fileType, fileId), e.getValue());
                }).toList();
        return new DashboardVO(softwareCount, releasedVersionCount, depPackageCount, releasedDepVersionCount,
                userCount, instanceCount, allDownloads.size(), logCount, trend, top);
    }

    private String fileName(String fileType, Long fileId) {
        if ("VERSION_FILE".equals(fileType)) {
            VersionFile f = versionFileMapper.selectById(fileId);
            return f == null ? "文件 #" + fileId : f.getFileName();
        }
        if ("DEP_FILE".equals(fileType)) {
            DepFile f = depFileMapper.selectById(fileId);
            return f == null ? "文件 #" + fileId : f.getFileName();
        }
        return "文件 #" + fileId;
    }

    private static long nz(Long value) {
        return value == null ? 0 : value;
    }
}
