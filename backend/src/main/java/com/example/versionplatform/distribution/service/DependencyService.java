package com.example.versionplatform.distribution.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.versionplatform.common.BusinessException;
import com.example.versionplatform.common.HashUtil;
import com.example.versionplatform.common.PageResult;
import com.example.versionplatform.distribution.dto.DistributionDtos.DepVersionDetailVO;
import com.example.versionplatform.distribution.dto.DistributionDtos.DepVersionSaveRequest;
import com.example.versionplatform.distribution.dto.DistributionDtos.PackageDetailVO;
import com.example.versionplatform.distribution.dto.DistributionDtos.PackageSaveRequest;
import com.example.versionplatform.distribution.dto.DistributionDtos.RelationRequest;
import com.example.versionplatform.distribution.entity.DepFile;
import com.example.versionplatform.distribution.entity.DepPackage;
import com.example.versionplatform.distribution.entity.DepVersion;
import com.example.versionplatform.distribution.entity.DownloadRecord;
import com.example.versionplatform.distribution.mapper.DepFileMapper;
import com.example.versionplatform.distribution.mapper.DepPackageMapper;
import com.example.versionplatform.distribution.mapper.DepVersionMapper;
import com.example.versionplatform.distribution.mapper.DownloadRecordMapper;
import com.example.versionplatform.distribution.resolver.SemVer;
import com.example.versionplatform.security.SecurityUtil;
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
public class DependencyService {

    private static final List<String> PUBLIC_VISIBLE = List.of("RELEASED", "DEPRECATED");

    private final DepPackageMapper packageMapper;
    private final DepVersionMapper depVersionMapper;
    private final DepFileMapper depFileMapper;
    private final DownloadRecordMapper downloadRecordMapper;
    private final DependencyRelationService relationService;
    private final StorageService storageService;
    private final AuditService auditService;

    // ------------------------------------------------------------------ 依赖包

    public PageResult<DepPackage> pagePackages(String keyword, String category, long pageNum, long pageSize, boolean admin) {
        long pn = Math.max(1, pageNum);
        long ps = Math.min(100, Math.max(1, pageSize));
        LambdaQueryWrapper<DepPackage> wrapper = new LambdaQueryWrapper<>();
        if (!admin) {
            wrapper.eq(DepPackage::getStatus, "ACTIVE");
        }
        if (StringUtils.hasText(keyword)) {
            String kw = keyword.trim();
            wrapper.and(w -> w.like(DepPackage::getNamespace, kw)
                    .or().like(DepPackage::getName, kw)
                    .or().like(DepPackage::getDisplayName, kw)
                    .or().like(DepPackage::getDescription, kw));
        }
        if (StringUtils.hasText(category)) {
            wrapper.eq(DepPackage::getCategory, category.trim());
        }
        wrapper.orderByDesc(DepPackage::getId);
        IPage<DepPackage> page = packageMapper.selectPage(new Page<>(pn, ps), wrapper);
        return PageResult.of(page.getRecords(), page.getTotal(), pn, ps);
    }

    public PackageDetailVO getPublicPackageDetail(Long packageId) {
        DepPackage pkg = packageMapper.selectById(packageId);
        if (pkg == null || !"ACTIVE".equals(pkg.getStatus())) {
            throw BusinessException.notFound("依赖包不存在或已归档");
        }
        return new PackageDetailVO(pkg, listVersions(packageId, false));
    }

    public PackageDetailVO getAdminPackageDetail(Long packageId) {
        DepPackage pkg = requirePackage(packageId);
        return new PackageDetailVO(pkg, listVersions(packageId, true));
    }

    private List<DepVersion> listVersions(Long packageId, boolean admin) {
        LambdaQueryWrapper<DepVersion> wrapper = new LambdaQueryWrapper<DepVersion>()
                .eq(DepVersion::getPackageId, packageId);
        if (!admin) {
            wrapper.in(DepVersion::getStatus, PUBLIC_VISIBLE);
        }
        List<DepVersion> list = new ArrayList<>(depVersionMapper.selectList(wrapper));
        list.sort(Comparator.comparing((DepVersion v) -> {
            try {
                return SemVer.parse(v.getVersion());
            } catch (IllegalArgumentException e) {
                return SemVer.of(0, 0, 0);
            }
        }).reversed());
        return list;
    }

    @Transactional
    public DepPackage createPackage(PackageSaveRequest request) {
        Long dup = packageMapper.selectCount(new LambdaQueryWrapper<DepPackage>()
                .eq(DepPackage::getNamespace, request.namespace().trim())
                .eq(DepPackage::getName, request.name().trim()));
        if (dup != null && dup > 0) {
            throw BusinessException.conflict("依赖坐标已存在：" + request.namespace() + ":" + request.name());
        }
        LocalDateTime now = LocalDateTime.now();
        DepPackage pkg = new DepPackage();
        pkg.setNamespace(request.namespace().trim());
        pkg.setName(request.name().trim());
        pkg.setDisplayName(StringUtils.hasText(request.displayName()) ? request.displayName().trim() : request.name().trim());
        pkg.setCategory(StringUtils.hasText(request.category()) ? request.category() : "LIB");
        pkg.setDescription(trimToNull(request.description()));
        pkg.setHomepage(trimToNull(request.homepage()));
        pkg.setLicense(trimToNull(request.license()));
        pkg.setStatus(StringUtils.hasText(request.status()) ? request.status() : "ACTIVE");
        pkg.setCreatedBy(SecurityUtil.currentUserId());
        pkg.setCreatedAt(now);
        pkg.setUpdatedAt(now);
        packageMapper.insert(pkg);
        auditService.record("dependency", "create-package", "dep-package", pkg.getId(),
                "新建依赖包 " + pkg.getNamespace() + ":" + pkg.getName());
        return pkg;
    }

    @Transactional
    public DepPackage updatePackage(Long packageId, PackageSaveRequest request) {
        DepPackage pkg = requirePackage(packageId);
        Long dup = packageMapper.selectCount(new LambdaQueryWrapper<DepPackage>()
                .eq(DepPackage::getNamespace, request.namespace().trim())
                .eq(DepPackage::getName, request.name().trim())
                .ne(DepPackage::getId, packageId));
        if (dup != null && dup > 0) {
            throw BusinessException.conflict("依赖坐标已存在：" + request.namespace() + ":" + request.name());
        }
        pkg.setNamespace(request.namespace().trim());
        pkg.setName(request.name().trim());
        pkg.setDisplayName(StringUtils.hasText(request.displayName()) ? request.displayName().trim() : pkg.getName());
        if (StringUtils.hasText(request.category())) {
            pkg.setCategory(request.category());
        }
        pkg.setDescription(trimToNull(request.description()));
        pkg.setHomepage(trimToNull(request.homepage()));
        pkg.setLicense(trimToNull(request.license()));
        if (StringUtils.hasText(request.status())) {
            pkg.setStatus(request.status());
        }
        pkg.setUpdatedAt(LocalDateTime.now());
        packageMapper.updateById(pkg);
        auditService.record("dependency", "update-package", "dep-package", packageId,
                "编辑依赖包 " + pkg.getNamespace() + ":" + pkg.getName());
        return pkg;
    }

    // ------------------------------------------------------------------ 依赖版本

    @Transactional
    public DepVersion createVersion(Long packageId, DepVersionSaveRequest request) {
        DepPackage pkg = requirePackage(packageId);
        Long dup = depVersionMapper.selectCount(new LambdaQueryWrapper<DepVersion>()
                .eq(DepVersion::getPackageId, packageId).eq(DepVersion::getVersion, request.version().trim()));
        if (dup != null && dup > 0) {
            throw BusinessException.conflict("该依赖包下已存在版本 " + request.version());
        }
        LocalDateTime now = LocalDateTime.now();
        DepVersion version = new DepVersion();
        version.setPackageId(packageId);
        version.setVersion(request.version().trim());
        version.setStatus("DRAFT");
        version.setReleaseNotes(trimToNull(request.releaseNotes()));
        version.setCreatedBy(SecurityUtil.currentUserId());
        version.setCreatedAt(now);
        version.setUpdatedAt(now);
        depVersionMapper.insert(version);
        auditService.record("dependency", "create-version", "dep-version", version.getId(),
                pkg.getNamespace() + ":" + pkg.getName() + " " + version.getVersion());
        return version;
    }

    @Transactional
    public DepVersion updateVersion(Long versionId, DepVersionSaveRequest request) {
        DepVersion version = requireDepVersion(versionId);
        if (!"DRAFT".equals(version.getStatus())) {
            throw BusinessException.conflict("只有草稿状态的依赖版本可以修改");
        }
        String newVersion = request.version().trim();
        if (!newVersion.equals(version.getVersion())) {
            Long dup = depVersionMapper.selectCount(new LambdaQueryWrapper<DepVersion>()
                    .eq(DepVersion::getPackageId, version.getPackageId())
                    .eq(DepVersion::getVersion, newVersion).ne(DepVersion::getId, versionId));
            if (dup != null && dup > 0) {
                throw BusinessException.conflict("该依赖包下已存在版本 " + newVersion);
            }
        }
        version.setVersion(newVersion);
        version.setReleaseNotes(trimToNull(request.releaseNotes()));
        version.setUpdatedAt(LocalDateTime.now());
        depVersionMapper.updateById(version);
        auditService.record("dependency", "update-version", "dep-version", versionId, "修改草稿依赖版本 " + newVersion);
        return version;
    }

    @Transactional
    public DepFile uploadFile(Long depVersionId, MultipartFile file) {
        DepVersion version = requireDepVersion(depVersionId);
        if (!"DRAFT".equals(version.getStatus())) {
            throw BusinessException.conflict("只有草稿状态的依赖版本可以上传文件");
        }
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
        String key = "dependencies/" + depVersionId + "/" + UUID.randomUUID().toString().replace("-", "") + "_" + fileName;
        String contentType = StringUtils.hasText(file.getContentType()) ? file.getContentType() : "application/octet-stream";
        storageService.put(key, bytes, contentType);
        DepFile df = new DepFile();
        df.setDepVersionId(depVersionId);
        df.setFileName(fileName);
        df.setStorageKey(key);
        df.setSize((long) bytes.length);
        df.setSha256(HashUtil.sha256(bytes));
        df.setSha1(HashUtil.sha1(bytes));
        df.setMd5(HashUtil.md5(bytes));
        df.setContentType(contentType);
        df.setCreatedAt(LocalDateTime.now());
        depFileMapper.insert(df);
        version.setUpdatedAt(LocalDateTime.now());
        depVersionMapper.updateById(version);
        auditService.record("dependency", "upload-file", "dep-version", depVersionId,
                "上传依赖文件 " + fileName + " (" + bytes.length + " bytes, sha256=" + df.getSha256() + ")");
        return df;
    }

    @Transactional
    public void deleteFile(Long depVersionId, Long fileId) {
        DepVersion version = requireDepVersion(depVersionId);
        if (!"DRAFT".equals(version.getStatus())) {
            throw BusinessException.conflict("只有草稿状态的依赖版本可以删除文件");
        }
        DepFile df = depFileMapper.selectById(fileId);
        if (df == null || !df.getDepVersionId().equals(depVersionId)) {
            throw BusinessException.notFound("依赖文件不存在");
        }
        depFileMapper.deleteById(fileId);
        storageService.delete(df.getStorageKey());
        auditService.record("dependency", "delete-file", "dep-version", depVersionId, "删除依赖文件 " + df.getFileName());
    }

    @Transactional
    public void saveDependencies(Long depVersionId, List<RelationRequest> relations) {
        DepVersion version = requireDepVersion(depVersionId);
        if (!"DRAFT".equals(version.getStatus())) {
            throw BusinessException.conflict("只有草稿状态的依赖版本可以修改依赖关系");
        }
        if (relations != null) {
            for (RelationRequest req : relations) {
                if (req.targetPackageId() != null && req.targetPackageId().equals(version.getPackageId())) {
                    throw BusinessException.badRequest("依赖版本不能直接依赖自己所在的依赖包");
                }
            }
        }
        relationService.replaceRelations("DEP_VERSION", depVersionId, relations);
        version.setUpdatedAt(LocalDateTime.now());
        depVersionMapper.updateById(version);
        auditService.record("dependency", "save-dependencies", "dep-version", depVersionId,
                "保存传递依赖 " + (relations == null ? 0 : relations.size()) + " 条");
    }

    @Transactional
    public DepVersion publishVersion(Long depVersionId) {
        DepVersion version = requireDepVersion(depVersionId);
        if (!"DRAFT".equals(version.getStatus())) {
            throw BusinessException.conflict("只有草稿状态的依赖版本可以发布，当前状态：" + version.getStatus());
        }
        Long fileCount = depFileMapper.selectCount(new LambdaQueryWrapper<DepFile>()
                .eq(DepFile::getDepVersionId, depVersionId));
        if (fileCount == null || fileCount == 0) {
            throw BusinessException.badRequest("请先上传依赖文件再发布");
        }
        DepPackage pkg = requirePackage(version.getPackageId());
        if (!"ACTIVE".equals(pkg.getStatus())) {
            throw BusinessException.conflict("所属依赖包已归档，无法发布新版本");
        }
        LocalDateTime now = LocalDateTime.now();
        version.setStatus("RELEASED");
        version.setPublishedAt(now);
        version.setUpdatedAt(now);
        depVersionMapper.updateById(version);
        auditService.record("dependency", "publish-version", "dep-version", depVersionId,
                "发布 " + pkg.getNamespace() + ":" + pkg.getName() + " " + version.getVersion());
        return version;
    }

    @Transactional
    public DepVersion deprecateVersion(Long depVersionId) {
        DepVersion version = requireDepVersion(depVersionId);
        if (!"RELEASED".equals(version.getStatus())) {
            throw BusinessException.conflict("只有已发布的依赖版本可以弃用");
        }
        version.setStatus("DEPRECATED");
        version.setUpdatedAt(LocalDateTime.now());
        depVersionMapper.updateById(version);
        auditService.record("dependency", "deprecate-version", "dep-version", depVersionId, "弃用依赖版本 " + version.getVersion());
        return version;
    }

    @Transactional
    public DepVersion yankVersion(Long depVersionId) {
        DepVersion version = requireDepVersion(depVersionId);
        if (!List.of("RELEASED", "DEPRECATED").contains(version.getStatus())) {
            throw BusinessException.conflict("只有已发布或已弃用的依赖版本可以召回");
        }
        version.setStatus("YANKED");
        version.setUpdatedAt(LocalDateTime.now());
        depVersionMapper.updateById(version);
        auditService.record("dependency", "yank-version", "dep-version", depVersionId, "召回依赖版本 " + version.getVersion());
        return version;
    }

    // ------------------------------------------------------------------ 依赖版本详情

    public DepVersionDetailVO getPublicVersionDetail(Long depVersionId) {
        DepVersion version = depVersionMapper.selectById(depVersionId);
        if (version == null || !PUBLIC_VISIBLE.contains(version.getStatus())) {
            throw BusinessException.notFound("依赖版本不存在或尚未发布");
        }
        DepPackage pkg = packageMapper.selectById(version.getPackageId());
        if (pkg == null || !"ACTIVE".equals(pkg.getStatus())) {
            throw BusinessException.notFound("所属依赖包不存在或已归档");
        }
        return buildDepVersionDetail(version, pkg);
    }

    public DepVersionDetailVO getAdminVersionDetail(Long depVersionId) {
        DepVersion version = requireDepVersion(depVersionId);
        DepPackage pkg = requirePackage(version.getPackageId());
        return buildDepVersionDetail(version, pkg);
    }

    private DepVersionDetailVO buildDepVersionDetail(DepVersion version, DepPackage pkg) {
        List<DepFile> files = depFileMapper.selectList(new LambdaQueryWrapper<DepFile>()
                .eq(DepFile::getDepVersionId, version.getId()).orderByAsc(DepFile::getId));
        long downloads = 0;
        if (!files.isEmpty()) {
            List<Long> ids = files.stream().map(DepFile::getId).toList();
            Long count = downloadRecordMapper.selectCount(new LambdaQueryWrapper<DownloadRecord>()
                    .eq(DownloadRecord::getFileType, "DEP_FILE").eq(DownloadRecord::getStatus, "SUCCESS")
                    .in(DownloadRecord::getFileId, ids));
            downloads = count == null ? 0 : count;
        }
        return new DepVersionDetailVO(version, pkg, files,
                relationService.listViews("DEP_VERSION", version.getId()), downloads);
    }

    public DepPackage requirePackage(Long id) {
        DepPackage pkg = packageMapper.selectById(id);
        if (pkg == null) {
            throw BusinessException.notFound("依赖包不存在");
        }
        return pkg;
    }

    public DepVersion requireDepVersion(Long id) {
        DepVersion version = depVersionMapper.selectById(id);
        if (version == null) {
            throw BusinessException.notFound("依赖版本不存在");
        }
        return version;
    }

    private static String trimToNull(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }
}
