package com.example.versionplatform.admin.dto;

import java.util.List;

public record DashboardVO(long softwareCount, long releasedVersionCount, long depPackageCount,
                          long releasedDepVersionCount, long userCount, long instanceCount,
                          long downloadCount, long logCount, List<TrendPoint> downloadsTrend,
                          List<TopDownload> topDownloads) {

    public record TrendPoint(String date, long count) {
    }

    public record TopDownload(String fileType, Long fileId, String fileName, long count) {
    }
}
