package com.example.versionplatform.distribution.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.versionplatform.common.BusinessException;
import com.example.versionplatform.distribution.dto.TicketDtos.SourceOption;
import com.example.versionplatform.distribution.dto.TicketDtos.TicketRequest;
import com.example.versionplatform.distribution.dto.TicketDtos.TicketResponse;
import com.example.versionplatform.distribution.entity.DepFile;
import com.example.versionplatform.distribution.entity.DepPackage;
import com.example.versionplatform.distribution.entity.DepVersion;
import com.example.versionplatform.distribution.entity.DistSource;
import com.example.versionplatform.distribution.entity.DownloadRecord;
import com.example.versionplatform.distribution.mapper.DepFileMapper;
import com.example.versionplatform.distribution.mapper.DepPackageMapper;
import com.example.versionplatform.distribution.mapper.DepVersionMapper;
import com.example.versionplatform.distribution.mapper.DownloadRecordMapper;
import com.example.versionplatform.software.entity.AppSoftware;
import com.example.versionplatform.software.entity.SoftwareVersion;
import com.example.versionplatform.software.entity.VersionFile;
import com.example.versionplatform.software.mapper.AppSoftwareMapper;
import com.example.versionplatform.software.mapper.SoftwareVersionMapper;
import com.example.versionplatform.software.mapper.VersionFileMapper;
import com.example.versionplatform.storage.StorageService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.InputStreamResource;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

@Service
@RequiredArgsConstructor
public class FileDownloadService {

    private static final List<String> DOWNLOADABLE_STATUS = List.of("RELEASED", "DEPRECATED");
    private static final AtomicLong COUNTER = new AtomicLong();

    private final VersionFileMapper versionFileMapper;
    private final SoftwareVersionMapper versionMapper;
    private final AppSoftwareMapper softwareMapper;
    private final DepFileMapper depFileMapper;
    private final DepVersionMapper depVersionMapper;
    private final DepPackageMapper depPackageMapper;
    private final DownloadRecordMapper downloadRecordMapper;
    private final DistSourceService sourceService;
    private final TicketService ticketService;
    private final StorageService storageService;

    private record FileMeta(String fileType, Long fileId, String fileName, String storageKey, long size,
                            String sha256, String sha1, String md5, String contentType) {
    }

    public TicketResponse createTicket(TicketRequest request, Long userId) {
        FileMeta meta = loadDownloadable(request.fileType(), request.fileId());
        String token = ticketService.createToken(meta.fileType(), meta.fileId(), request.instanceId(), userId);
        List<DistSource> enabled = sourceService.listEnabled();
        List<SourceOption> options = enabled.stream()
                .map(s -> new SourceOption(s.getName(), s.getType(), s.getBaseUrl(), s.getPriority())).toList();
        String sourceName = options.isEmpty() ? "平台直连" : options.get(0).name();
        int expire = ticketService.expireSeconds();
        return new TicketResponse(ticketService.downloadUrl(token), meta.fileType(), meta.fileId(), meta.fileName(),
                meta.size(), meta.sha256(), meta.sha1(), meta.md5(),
                System.currentTimeMillis() / 1000 + expire, expire, sourceName, options);
    }

    public int ticketExpireSeconds() {
        return ticketService.expireSeconds();
    }

    public ResponseEntity<Resource> download(String token, HttpServletRequest request) {
        TicketService.TicketPayload payload = ticketService.verify(token);
        FileMeta meta = loadDownloadable(payload.fileType(), payload.fileId());
        recordDownload(payload, request);

        String presigned = storageService.presignedGetUrl(meta.storageKey(), meta.fileName(), ticketService.expireSeconds());
        if (presigned != null) {
            return ResponseEntity.status(302).location(URI.create(presigned)).build();
        }
        if (!storageService.exists(meta.storageKey())) {
            throw BusinessException.notFound("文件在存储中不存在，请联系管理员");
        }
        Resource resource;
        try {
            resource = new InputStreamResource(storageService.getStream(meta.storageKey()));
        } catch (Exception e) {
            throw BusinessException.notFound("读取文件失败");
        }
        MediaType mediaType;
        try {
            mediaType = MediaType.parseMediaType(StringUtils.hasText(meta.contentType()) ? meta.contentType() : "application/octet-stream");
        } catch (Exception e) {
            mediaType = MediaType.APPLICATION_OCTET_STREAM;
        }
        ContentDisposition disposition = ContentDisposition.attachment()
                .filename(meta.fileName(), StandardCharsets.UTF_8).build();
        return ResponseEntity.ok()
                .contentType(mediaType)
                .contentLength(meta.size())
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(resource);
    }

    private FileMeta loadDownloadable(String fileType, Long fileId) {
        if ("VERSION_FILE".equals(fileType)) {
            VersionFile file = versionFileMapper.selectById(fileId);
            if (file == null) {
                throw BusinessException.notFound("版本文件不存在");
            }
            SoftwareVersion version = versionMapper.selectById(file.getVersionId());
            if (version == null) {
                throw BusinessException.notFound("版本不存在");
            }
            if (!DOWNLOADABLE_STATUS.contains(version.getStatus())) {
                throw BusinessException.conflict("该版本当前不可下载（状态：" + version.getStatus() + "）");
            }
            AppSoftware software = softwareMapper.selectById(version.getSoftwareId());
            if (software == null || !"ACTIVE".equals(software.getStatus())) {
                throw BusinessException.conflict("所属软件已下架或归档");
            }
            return new FileMeta(fileType, file.getId(), file.getFileName(), file.getStorageKey(), file.getSize(),
                    file.getSha256(), file.getSha1(), file.getMd5(), file.getContentType());
        }
        if ("DEP_FILE".equals(fileType)) {
            DepFile file = depFileMapper.selectById(fileId);
            if (file == null) {
                throw BusinessException.notFound("依赖文件不存在");
            }
            DepVersion version = depVersionMapper.selectById(file.getDepVersionId());
            if (version == null) {
                throw BusinessException.notFound("依赖版本不存在");
            }
            if (!DOWNLOADABLE_STATUS.contains(version.getStatus())) {
                throw BusinessException.conflict("该依赖版本当前不可下载（状态：" + version.getStatus() + "）");
            }
            DepPackage pkg = depPackageMapper.selectById(version.getPackageId());
            if (pkg == null || !"ACTIVE".equals(pkg.getStatus())) {
                throw BusinessException.conflict("所属依赖包已归档");
            }
            return new FileMeta(fileType, file.getId(), file.getFileName(), file.getStorageKey(), file.getSize(),
                    file.getSha256(), file.getSha1(), file.getMd5(), file.getContentType());
        }
        throw BusinessException.badRequest("不支持的文件类型");
    }

    private void recordDownload(TicketService.TicketPayload payload, HttpServletRequest request) {
        DownloadRecord record = new DownloadRecord();
        record.setFileType(payload.fileType());
        record.setFileId(payload.fileId());
        record.setUserId(payload.userId());
        record.setInstanceId(payload.instanceId());
        String forwarded = request.getHeader("X-Forwarded-For");
        record.setIp(StringUtils.hasText(forwarded) ? forwarded.split(",")[0].trim() : request.getRemoteAddr());
        record.setStatus("SUCCESS");
        record.setCreatedAt(LocalDateTime.now());
        downloadRecordMapper.insert(record);
    }
}
