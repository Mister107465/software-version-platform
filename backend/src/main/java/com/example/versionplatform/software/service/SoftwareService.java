package com.example.versionplatform.software.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.example.versionplatform.common.BusinessException;
import com.example.versionplatform.common.HashUtil;
import com.example.versionplatform.distribution.mapper.DownloadRecordMapper;
import com.example.versionplatform.distribution.resolver.SemVer;
import com.example.versionplatform.security.SecurityUtil;
import com.example.versionplatform.software.dto.SoftwareDtos.ReviewRequest;
import com.example.versionplatform.software.dto.SoftwareDtos.SoftwareSaveRequest;
import com.example.versionplatform.software.dto.SoftwareDtos.SoftwareVO;
import com.example.versionplatform.software.dto.SoftwareDtos.VersionDetailVO;
import com.example.versionplatform.software.dto.SoftwareDtos.VersionSaveRequest;
import com.example.versionplatform.software.entity.AppSoftware;
import com.example.versionplatform.software.entity.SoftwareVersion;
import com.example.versionplatform.software.entity.VersionFile;
import com.example.versionplatform.software.entity.VersionReview;
import com.example.versionplatform.software.mapper.AppSoftwareMapper;
import com.example.versionplatform.software.mapper.SoftwareVersionMapper;
import com.example.versionplatform.software.mapper.VersionFileMapper;
import com.example.versionplatform.software.mapper.VersionReviewMapper;
import com.example.versionplatform.storage.StorageService;
import com.example.versionplatform.system.service.AuditService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class SoftwareService {

    private static final List<String> PUBLIC_VISIBLE = List.of("RELEASED", "DEPRECATED");
    private static final List<String> EDITABLE = List.of("DRAFT");

    private final AppSoftwareMapper softwareMapper;
    private final SoftwareVersionMapper versionMapper;
    private final VersionFileMapper fileMapper;
    private final VersionReviewMapper reviewMapper;
    private final DownloadRecordMapper downloadRecordMapper;
    private final com.example.versionplatform.distribution.service.DependencyRelationService relationService;
    private final StorageService storageService;
    private final AuditService auditService;

    // ------------------------------------------------------------------ 软件

    public List<SoftwareVO> listPublic(String keyword, String category) {
        LambdaQueryWrapper<AppSoftware> wrapper = new LambdaQueryWrapper<AppSoftware>()
                .eq(AppSoftware::getStatus, "ACTIVE");
        applySoftwareFilter(wrapper, keyword, category);
        wrapper.orderByDesc(AppSoftware::getId);
        return softwareMapper.selectList(wrapper).stream().map(s -> toSoftwareVO(s, false)).toList();
    }

    public List<SoftwareVO> listAdmin(String keyword, String category) {
        LambdaQueryWrapper<AppSoftware> wrapper = new LambdaQueryWrapper<>();
        applySoftwareFilter(wrapper, keyword, category);
        wrapper.orderByDesc(AppSoftware::getId);
        return softwareMapper.selectList(wrapper).stream().map(s -> toSoftwareVO(s, true)).toList();
    }

    private void applySoftwareFilter(LambdaQueryWrapper<AppSoftware> wrapper, String keyword, String category) {
        if (StringUtils.hasText(keyword)) {
            String kw = keyword.trim();
            wrapper.and(w -> w.like(AppSoftware::getName, kw)
                    .or().like(AppSoftware::getCode, kw)
                    .or().like(AppSoftware::getSummary, kw));
        }
        if (StringUtils.hasText(category)) {
            wrapper.eq(AppSoftware::getCategory, category.trim());
        }
    }

    public SoftwareVO getPublicSoftware(Long id) {
        AppSoftware software = softwareMapper.selectById(id);
        if (software == null || !"ACTIVE".equals(software.getStatus())) {
            throw BusinessException.notFound("软件不存在或已下架");
        }
        return toSoftwareVO(software, false);
    }

    public SoftwareVO getAdminSoftware(Long id) {
        AppSoftware software = softwareMapper.selectById(id);
        if (software == null) {
            throw BusinessException.notFound("软件不存在");
        }
        return toSoftwareVO(software, true);
    }

    @Transactional
    public SoftwareVO createSoftware(SoftwareSaveRequest request) {
        Long exists = softwareMapper.selectCount(new LambdaQueryWrapper<AppSoftware>()
                .eq(AppSoftware::getCode, request.code()));
        if (exists != null && exists > 0) {
            throw BusinessException.conflict("软件编码已存在：" + request.code());
        }
        LocalDateTime now = LocalDateTime.now();
        AppSoftware software = new AppSoftware();
        software.setCode(request.code().trim());
        software.setName(request.name().trim());
        software.setSummary(trimToNull(request.summary()));
        software.setDescription(trimToNull(request.description()));
        software.setIconUrl(trimToNull(request.iconUrl()));
        software.setCategory(StringUtils.hasText(request.category()) ? request.category().trim() : "GAME_CLIENT");
        software.setStatus(StringUtils.hasText(request.status()) ? request.status() : "ACTIVE");
        software.setCreatedBy(SecurityUtil.currentUserId());
        software.setCreatedAt(now);
        software.setUpdatedAt(now);
        softwareMapper.insert(software);
        auditService.record("software", "create", "software", software.getId(), "新建软件 " + software.getCode());
        return toSoftwareVO(software, true);
    }

    @Transactional
    public SoftwareVO updateSoftware(Long id, SoftwareSaveRequest request) {
        AppSoftware software = softwareMapper.selectById(id);
        if (software == null) {
            throw BusinessException.notFound("软件不存在");
        }
        Long dup = softwareMapper.selectCount(new LambdaQueryWrapper<AppSoftware>()
                .eq(AppSoftware::getCode, request.code().trim()).ne(AppSoftware::getId, id));
        if (dup != null && dup > 0) {
            throw BusinessException.conflict("软件编码已存在：" + request.code());
        }
        software.setCode(request.code().trim());
        software.setName(request.name().trim());
        software.setSummary(trimToNull(request.summary()));
        software.setDescription(trimToNull(request.description()));
        software.setIconUrl(trimToNull(request.iconUrl()));
        if (StringUtils.hasText(request.category())) {
            software.setCategory(request.category().trim());
        }
        if (StringUtils.hasText(request.status())) {
            software.setStatus(request.status());
        }
        software.setUpdatedAt(LocalDateTime.now());
        softwareMapper.updateById(software);
        auditService.record("software", "update", "software", id, "编辑软件 " + software.getCode());
        return toSoftwareVO(software, true);
    }

    public SoftwareVO toSoftwareVO(AppSoftware s, boolean admin) {
        List<SoftwareVersion> versions = versionMapper.selectList(new LambdaQueryWrapper<SoftwareVersion>()
                .eq(SoftwareVersion::getSoftwareId, s.getId()));
        long count = admin ? versions.size()
                : versions.stream().filter(v -> PUBLIC_VISIBLE.contains(v.getStatus())).count();
        String latest = versions.stream()
                .filter(v -> "RELEASED".equals(v.getStatus()))
                .max(Comparator.comparing((SoftwareVersion v) -> {
                    try {
                        return SemVer.parse(v.getVersionNo());
                    } catch (IllegalArgumentException e) {
                        return SemVer.of(0, 0, 0);
                    }
                }))
                .map(SoftwareVersion::getVersionNo).orElse(null);
        return new SoftwareVO(s.getId(), s.getCode(), s.getName(), s.getSummary(), s.getDescription(), s.getIconUrl(),
                s.getCategory(), s.getStatus(), s.getCreatedBy(), s.getCreatedAt(), s.getUpdatedAt(), count, latest);
    }

    // ------------------------------------------------------------------ 版本查询

    public List<SoftwareVersion> listPublicVersions(Long softwareId, String channel) {
        AppSoftware software = softwareMapper.selectById(softwareId);
        if (software == null || !"ACTIVE".equals(software.getStatus())) {
            throw BusinessException.notFound("软件不存在或已下架");
        }
        LambdaQueryWrapper<SoftwareVersion> wrapper = new LambdaQueryWrapper<SoftwareVersion>()
                .eq(SoftwareVersion::getSoftwareId, softwareId)
                .in(SoftwareVersion::getStatus, PUBLIC_VISIBLE);
        if (StringUtils.hasText(channel)) {
            wrapper.eq(SoftwareVersion::getChannel, channel.trim());
        }
        List<SoftwareVersion> list = new ArrayList<>(versionMapper.selectList(wrapper));
        list.sort(Comparator.comparing((SoftwareVersion v) -> {
            try {
                return SemVer.parse(v.getVersionNo());
            } catch (IllegalArgumentException e) {
                return SemVer.of(0, 0, 0);
            }
        }).reversed());
        return list;
    }

    public List<SoftwareVersion> listAdminVersions(Long softwareId, String status, String channel, String keyword) {
        LambdaQueryWrapper<SoftwareVersion> wrapper = new LambdaQueryWrapper<>();
        if (softwareId != null) {
            wrapper.eq(SoftwareVersion::getSoftwareId, softwareId);
        }
        if (StringUtils.hasText(status)) {
            wrapper.eq(SoftwareVersion::getStatus, status.trim());
        }
        if (StringUtils.hasText(channel)) {
            wrapper.eq(SoftwareVersion::getChannel, channel.trim());
        }
        if (StringUtils.hasText(keyword)) {
            wrapper.like(SoftwareVersion::getVersionNo, keyword.trim());
        }
        wrapper.orderByDesc(SoftwareVersion::getId);
        return versionMapper.selectList(wrapper);
    }

    public VersionDetailVO getPublicVersionDetail(Long versionId) {
        SoftwareVersion version = versionMapper.selectById(versionId);
        if (version == null || !PUBLIC_VISIBLE.contains(version.getStatus())) {
            throw BusinessException.notFound("版本不存在或尚未发布");
        }
        AppSoftware software = softwareMapper.selectById(version.getSoftwareId());
        if (software == null || !"ACTIVE".equals(software.getStatus())) {
            throw BusinessException.notFound("所属软件已下架");
        }
        return buildVersionDetail(version, software, false);
    }

    public VersionDetailVO getAdminVersionDetail(Long versionId) {
        SoftwareVersion version = requireVersion(versionId);
        AppSoftware software = softwareMapper.selectById(version.getSoftwareId());
        if (software == null) {
            throw BusinessException.notFound("所属软件不存在");
        }
        return buildVersionDetail(version, software, true);
    }

    private VersionDetailVO buildVersionDetail(SoftwareVersion version, AppSoftware software, boolean admin) {
        List<VersionFile> files = fileMapper.selectList(new LambdaQueryWrapper<VersionFile>()
                .eq(VersionFile::getVersionId, version.getId()).orderByAsc(VersionFile::getId));
        List<VersionReview> reviews = admin
                ? reviewMapper.selectList(new LambdaQueryWrapper<VersionReview>()
                .eq(VersionReview::getVersionId, version.getId()).orderByDesc(VersionReview::getId))
                : List.of();
        long downloads = countVersionDownloads(files);
        return new VersionDetailVO(version, toSoftwareVO(software, admin), files,
                relationService.listViews("VERSION", version.getId()), reviews, downloads);
    }

    private long countVersionDownloads(List<VersionFile> files) {
        if (files.isEmpty()) {
            return 0;
        }
        List<Long> ids = files.stream().map(VersionFile::getId).toList();
        Long count = downloadRecordMapper.selectCount(new LambdaQueryWrapper<com.example.versionplatform.distribution.entity.DownloadRecord>()
                .eq(com.example.versionplatform.distribution.entity.DownloadRecord::getFileType, "VERSION_FILE")
                .eq(com.example.versionplatform.distribution.entity.DownloadRecord::getStatus, "SUCCESS")
                .in(com.example.versionplatform.distribution.entity.DownloadRecord::getFileId, ids));
        return count == null ? 0 : count;
    }

    // ------------------------------------------------------------------ 版本维护

    @Transactional
    public SoftwareVersion createVersion(Long softwareId, VersionSaveRequest request) {
        AppSoftware software = softwareMapper.selectById(softwareId);
        if (software == null) {
            throw BusinessException.notFound("软件不存在");
        }
        Long dup = versionMapper.selectCount(new LambdaQueryWrapper<SoftwareVersion>()
                .eq(SoftwareVersion::getSoftwareId, softwareId).eq(SoftwareVersion::getVersionNo, request.versionNo().trim()));
        if (dup != null && dup > 0) {
            throw BusinessException.conflict("该软件下已存在版本号 " + request.versionNo());
        }
        LocalDateTime now = LocalDateTime.now();
        Long uid = SecurityUtil.currentUserId();
        SoftwareVersion version = new SoftwareVersion();
        version.setSoftwareId(softwareId);
        version.setVersionNo(request.versionNo().trim());
        version.setChannel(request.channel());
        version.setStatus("DRAFT");
        version.setReleaseNotes(trimToNull(request.releaseNotes()));
        version.setReleaseDate(request.releaseDate());
        version.setCreatedBy(uid);
        version.setUpdatedBy(uid);
        version.setCreatedAt(now);
        version.setUpdatedAt(now);
        version.setLockVersion(0);
        versionMapper.insert(version);
        auditService.record("version", "create-draft", "version", version.getId(),
                software.getCode() + " " + version.getVersionNo());
        return version;
    }

    @Transactional
    public SoftwareVersion updateVersion(Long versionId, VersionSaveRequest request) {
        SoftwareVersion version = requireVersion(versionId);
        requireEditable(version, "只有草稿状态的版本可以修改");
        String newNo = request.versionNo().trim();
        if (!newNo.equals(version.getVersionNo())) {
            Long dup = versionMapper.selectCount(new LambdaQueryWrapper<SoftwareVersion>()
                    .eq(SoftwareVersion::getSoftwareId, version.getSoftwareId())
                    .eq(SoftwareVersion::getVersionNo, newNo).ne(SoftwareVersion::getId, versionId));
            if (dup != null && dup > 0) {
                throw BusinessException.conflict("该软件下已存在版本号 " + newNo);
            }
        }
        version.setVersionNo(newNo);
        version.setChannel(request.channel());
        version.setReleaseNotes(trimToNull(request.releaseNotes()));
        version.setReleaseDate(request.releaseDate());
        version.setUpdatedBy(SecurityUtil.currentUserId());
        version.setUpdatedAt(LocalDateTime.now());
        updateVersionChecked(version);
        auditService.record("version", "update", "version", versionId, "修改草稿版本 " + newNo);
        return version;
    }

    @Transactional
    public VersionFile uploadVersionFile(Long versionId, MultipartFile file, boolean primary) {
        SoftwareVersion version = requireVersion(versionId);
        requireEditable(version, "只有草稿状态的版本可以上传文件");
        if (file == null || file.isEmpty()) {
            throw BusinessException.badRequest("上传文件不能为空");
        }
        if (file.getSize() > 200L * 1024 * 1024) {
            throw BusinessException.badRequest("单个文件不能超过 200MB");
        }
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException e) {
            throw BusinessException.badRequest("读取上传文件失败");
        }
        String fileName = HashUtil.sanitizeFileName(file.getOriginalFilename());
        String key = "versions/" + versionId + "/" + UUID.randomUUID().toString().replace("-", "") + "_" + fileName;
        String contentType = StringUtils.hasText(file.getContentType()) ? file.getContentType() : "application/octet-stream";
        storageService.put(key, bytes, contentType);
        LocalDateTime now = LocalDateTime.now();
        if (primary) {
            fileMapper.update(null, new LambdaUpdateWrapper<VersionFile>()
                    .eq(VersionFile::getVersionId, versionId).set(VersionFile::getIsPrimary, 0));
        }
        VersionFile vf = new VersionFile();
        vf.setVersionId(versionId);
        vf.setFileName(fileName);
        vf.setStorageKey(key);
        vf.setSize((long) bytes.length);
        vf.setSha256(HashUtil.sha256(bytes));
        vf.setSha1(HashUtil.sha1(bytes));
        vf.setMd5(HashUtil.md5(bytes));
        vf.setContentType(contentType);
        vf.setIsPrimary(primary ? 1 : 0);
        vf.setCreatedAt(now);
        fileMapper.insert(vf);
        version.setUpdatedBy(SecurityUtil.currentUserId());
        version.setUpdatedAt(now);
        versionMapper.updateById(version);
        auditService.record("version", "upload-file", "version", versionId,
                "上传文件 " + fileName + " (" + bytes.length + " bytes, sha256=" + vf.getSha256() + ")");
        return vf;
    }

    @Transactional
    public void deleteVersionFile(Long versionId, Long fileId) {
        SoftwareVersion version = requireVersion(versionId);
        requireEditable(version, "只有草稿状态的版本可以删除文件");
        VersionFile vf = fileMapper.selectById(fileId);
        if (vf == null || !vf.getVersionId().equals(versionId)) {
            throw BusinessException.notFound("文件不存在");
        }
        fileMapper.deleteById(fileId);
        storageService.delete(vf.getStorageKey());
        auditService.record("version", "delete-file", "version", versionId, "删除文件 " + vf.getFileName());
    }

    @Transactional
    public void saveDependencies(Long versionId, List<com.example.versionplatform.distribution.dto.DistributionDtos.RelationRequest> relations) {
        SoftwareVersion version = requireVersion(versionId);
        requireEditable(version, "只有草稿状态的版本可以修改依赖声明");
        relationService.replaceRelations("VERSION", versionId, relations);
        version.setUpdatedBy(SecurityUtil.currentUserId());
        version.setUpdatedAt(LocalDateTime.now());
        versionMapper.updateById(version);
        auditService.record("version", "save-dependencies", "version", versionId,
                "保存依赖声明 " + (relations == null ? 0 : relations.size()) + " 条");
    }

    @Transactional
    public SoftwareVersion submitVersion(Long versionId) {
        SoftwareVersion version = requireVersion(versionId);
        if (!"DRAFT".equals(version.getStatus())) {
            throw BusinessException.conflict("只有草稿状态的版本可以提交审核，当前状态：" + version.getStatus());
        }
        List<VersionFile> files = fileMapper.selectList(new LambdaQueryWrapper<VersionFile>()
                .eq(VersionFile::getVersionId, versionId));
        if (files.isEmpty()) {
            throw BusinessException.badRequest("请先上传至少一个版本制品文件再提交审核");
        }
        if (files.stream().noneMatch(f -> Integer.valueOf(1).equals(f.getIsPrimary()))) {
            throw BusinessException.badRequest("请指定一个主文件后再提交审核");
        }
        version.setStatus("PENDING");
        version.setUpdatedBy(SecurityUtil.currentUserId());
        version.setUpdatedAt(LocalDateTime.now());
        updateVersionChecked(version);
        auditService.record("version", "submit-review", "version", versionId, "提交审核 " + version.getVersionNo());
        return version;
    }

    @Transactional
    public SoftwareVersion reviewVersion(Long versionId, ReviewRequest request) {
        SoftwareVersion version = requireVersion(versionId);
        if (!"PENDING".equals(version.getStatus())) {
            throw BusinessException.conflict("只有待审核状态的版本可以审核，当前状态：" + version.getStatus());
        }
        boolean approved = Boolean.TRUE.equals(request.approved());
        if (!approved && !StringUtils.hasText(request.comment())) {
            throw BusinessException.badRequest("驳回时请填写审核意见");
        }
        LocalDateTime now = LocalDateTime.now();
        Long reviewerId = SecurityUtil.currentUserId();
        VersionReview review = new VersionReview();
        review.setVersionId(versionId);
        review.setReviewerId(reviewerId);
        review.setResult(approved ? "APPROVED" : "REJECTED");
        review.setComment(trimToNull(request.comment()));
        review.setCreatedAt(now);
        reviewMapper.insert(review);
        version.setStatus(approved ? "APPROVED" : "DRAFT");
        version.setUpdatedBy(reviewerId);
        version.setUpdatedAt(now);
        updateVersionChecked(version);
        auditService.record("version", approved ? "review-approve" : "review-reject", "version", versionId,
                "审核结论：" + review.getResult() + (review.getComment() == null ? "" : "，意见：" + review.getComment()));
        return version;
    }

    @Transactional
    public SoftwareVersion releaseVersion(Long versionId) {
        SoftwareVersion version = requireVersion(versionId);
        if (!"APPROVED".equals(version.getStatus())) {
            throw BusinessException.conflict("只有审核通过（待发布）的版本可以发布，当前状态：" + version.getStatus());
        }
        LocalDateTime now = LocalDateTime.now();
        version.setStatus("RELEASED");
        version.setPublishedAt(now);
        version.setPublishedBy(SecurityUtil.currentUserId());
        version.setUpdatedBy(SecurityUtil.currentUserId());
        version.setUpdatedAt(now);
        if (version.getReleaseDate() == null) {
            version.setReleaseDate(now.toLocalDate());
        }
        updateVersionChecked(version);
        auditService.record("version", "release", "version", versionId, "发布版本 " + version.getVersionNo());
        return version;
    }

    @Transactional
    public SoftwareVersion deprecateVersion(Long versionId) {
        SoftwareVersion version = requireVersion(versionId);
        if (!"RELEASED".equals(version.getStatus())) {
            throw BusinessException.conflict("只有已发布版本可以弃用，当前状态：" + version.getStatus());
        }
        version.setStatus("DEPRECATED");
        version.setUpdatedBy(SecurityUtil.currentUserId());
        version.setUpdatedAt(LocalDateTime.now());
        updateVersionChecked(version);
        auditService.record("version", "deprecate", "version", versionId, "弃用版本 " + version.getVersionNo());
        return version;
    }

    @Transactional
    public SoftwareVersion yankVersion(Long versionId) {
        SoftwareVersion version = requireVersion(versionId);
        if (!List.of("RELEASED", "DEPRECATED").contains(version.getStatus())) {
            throw BusinessException.conflict("只有已发布或已弃用的版本可以召回，当前状态：" + version.getStatus());
        }
        version.setStatus("YANKED");
        version.setUpdatedBy(SecurityUtil.currentUserId());
        version.setUpdatedAt(LocalDateTime.now());
        updateVersionChecked(version);
        auditService.record("version", "yank", "version", versionId, "召回版本 " + version.getVersionNo());
        return version;
    }

    private void updateVersionChecked(SoftwareVersion version) {
        int rows = versionMapper.updateById(version);
        if (rows == 0) {
            throw BusinessException.conflict("版本已被其他人修改，请刷新后重试");
        }
    }

    private void requireEditable(SoftwareVersion version, String message) {
        if (!EDITABLE.contains(version.getStatus())) {
            throw BusinessException.conflict(message + "，当前状态：" + version.getStatus());
        }
    }

    private SoftwareVersion requireVersion(Long versionId) {
        SoftwareVersion version = versionMapper.selectById(versionId);
        if (version == null) {
            throw BusinessException.notFound("版本不存在");
        }
        return version;
    }

    private static String trimToNull(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }
}
