package com.example.versionplatform.config;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.versionplatform.common.HashUtil;
import com.example.versionplatform.distribution.dto.DistributionDtos.RelationRequest;
import com.example.versionplatform.distribution.entity.DepConflict;
import com.example.versionplatform.distribution.entity.DepFile;
import com.example.versionplatform.distribution.entity.DepPackage;
import com.example.versionplatform.distribution.entity.DepVersion;
import com.example.versionplatform.distribution.entity.DistSource;
import com.example.versionplatform.distribution.entity.DepFile;
import com.example.versionplatform.distribution.entity.DownloadRecord;
import com.example.versionplatform.distribution.mapper.DepConflictMapper;
import com.example.versionplatform.distribution.mapper.DepFileMapper;
import com.example.versionplatform.distribution.mapper.DepPackageMapper;
import com.example.versionplatform.distribution.mapper.DepVersionMapper;
import com.example.versionplatform.distribution.mapper.DistSourceMapper;
import com.example.versionplatform.distribution.mapper.DepFileMapper;
import com.example.versionplatform.distribution.mapper.DownloadRecordMapper;
import com.example.versionplatform.distribution.service.DependencyRelationService;
import com.example.versionplatform.software.entity.AppSoftware;
import com.example.versionplatform.software.entity.SoftwareVersion;
import com.example.versionplatform.software.entity.VersionFile;
import com.example.versionplatform.software.mapper.VersionFileMapper;
import com.example.versionplatform.software.mapper.AppSoftwareMapper;
import com.example.versionplatform.software.mapper.SoftwareVersionMapper;
import com.example.versionplatform.software.mapper.VersionFileMapper;
import com.example.versionplatform.storage.StorageService;
import com.example.versionplatform.system.entity.SysUser;
import com.example.versionplatform.system.mapper.SysUserMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * 演示数据：分发源、依赖包/版本/文件/传递依赖、示例软件版本与文件、不兼容规则。
 * 幂等：按编码/坐标/版本号检查，已存在的跳过。
 */
@Slf4j
@Component
@Order(2)
@RequiredArgsConstructor
public class DemoDataInitializer implements CommandLineRunner {

    private final AppProperties properties;
    private final DistSourceMapper sourceMapper;
    private final DownloadRecordMapper downloadRecordMapper;
    private final DepPackageMapper packageMapper;
    private final DepVersionMapper depVersionMapper;
    private final DepFileMapper depFileMapper;
    private final DepConflictMapper conflictMapper;
    private final AppSoftwareMapper softwareMapper;
    private final SoftwareVersionMapper versionMapper;
    private final VersionFileMapper versionFileMapper;
    private final SysUserMapper userMapper;
    private final DependencyRelationService relationService;
    private final StorageService storageService;

    private final Map<String, DepPackage> packages = new LinkedHashMap<>();
    private final Map<String, DepVersion> depVersions = new LinkedHashMap<>();

    @Override
    @Transactional
    public void run(String... args) throws Exception {
        if (!properties.isSeedDemo()) {
            return;
        }
        seedSources();
        seedDependencies();
        seedSoftware();
        seedDownloadHistory();
        log.info("演示数据检查完成：依赖包 {} 个，演示软件 {} 个", packages.size(), 2);
    }

    /**
     * 仅供演示的示例下载历史（真实下载记录为空时才生成，分布在最近 7 天，便于展示趋势与热门排行）。
     */
    private void seedDownloadHistory() {
        Long existing = downloadRecordMapper.selectCount(null);
        if (existing != null && existing > 0) {
            return;
        }
        List<VersionFile> versionFiles = versionFileMapper.selectList(null);
        List<DepFile> depFiles = depFileMapper.selectList(null);
        if (versionFiles.isEmpty() && depFiles.isEmpty()) {
            return;
        }
        int[] perDay = {4, 3, 5, 2, 6, 3, 2};
        LocalDateTime now = LocalDateTime.now();
        int seq = 0;
        for (int daysAgo = 0; daysAgo < perDay.length; daysAgo++) {
            for (int i = 0; i < perDay[daysAgo]; i++) {
                int total = versionFiles.size() + depFiles.size();
                int pick = (seq * 3 + daysAgo) % total;
                DownloadRecord record = new DownloadRecord();
                if (pick < versionFiles.size()) {
                    record.setFileType("VERSION_FILE");
                    record.setFileId(versionFiles.get(pick).getId());
                } else {
                    record.setFileType("DEP_FILE");
                    record.setFileId(depFiles.get(pick - versionFiles.size()).getId());
                }
                record.setUserId(userId("user"));
                record.setIp("127.0.0.1");
                record.setStatus("SUCCESS");
                LocalDateTime time = now.minusDays(daysAgo).withHour(9 + (i * 2) % 12).withMinute((seq * 7) % 60).withSecond(0).withNano(0);
                record.setCreatedAt(time);
                downloadRecordMapper.insert(record);
                seq++;
            }
        }
        log.info("已初始化示例下载历史 {} 条（仅演示用）", seq);
    }

    private void seedSources() {
        Long count = sourceMapper.selectCount(null);
        if (count != null && count > 0) {
            return;
        }
        LocalDateTime now = LocalDateTime.now();
        DistSource main = new DistSource();
        main.setName("平台主站直连");
        main.setType("LOCAL");
        main.setBaseUrl("/api/v1/files/download");
        main.setPriority(10);
        main.setStatus("ENABLED");
        main.setLastHealthAt(now);
        main.setLastHealthOk(1);
        main.setCreatedAt(now);
        main.setUpdatedAt(now);
        sourceMapper.insert(main);

        DistSource backup = new DistSource();
        backup.setName("备用镜像（示例，未启用）");
        backup.setType("HTTP");
        backup.setBaseUrl("https://mirror.example.com/version-platform");
        backup.setPriority(20);
        backup.setStatus("DISABLED");
        backup.setCreatedAt(now);
        backup.setUpdatedAt(now);
        sourceMapper.insert(backup);
    }

    private void seedDependencies() throws Exception {
        ensurePackage("org.yunfan", "jvm-runtime", "Java 运行时封装", "RUNTIME",
                "为客户端提供统一的 Java 运行时基线，与客户端版本解耦分发。", "https://example.com/jvm-runtime", "GPL-2.0");
        ensurePackage("org.yunfan", "core-lib", "核心基础库", "LIB",
                "提供事件总线、配置加载、日志桥接等基础能力，被插件与界面库共同依赖。", "https://example.com/core-lib", "Apache-2.0");
        ensurePackage("org.yunfan", "ui-kit", "界面组件库", "LIB",
                "统一的界面主题、控件与布局组件，依赖核心基础库 1.x。", "https://example.com/ui-kit", "MIT");
        ensurePackage("org.yunfan", "world-edit", "世界编辑器", "PLUGIN",
                "可视化编辑地形与建筑，需要核心基础库 1.x。", "https://example.com/world-edit", "MIT");
        ensurePackage("org.yunfan", "legacy-bridge", "旧版桥接插件", "PLUGIN",
                "用于加载旧版扩展，依赖核心基础库 2.x。", "https://example.com/legacy-bridge", "Apache-2.0");
        ensurePackage("org.yunfan", "audio-pack", "音效增强包", "ASSET",
                "可选的额外环境音效资源包。", "https://example.com/audio-pack", "CC-BY-4.0");

        seedDepVersion("org.yunfan:jvm-runtime", "17.0.1", "RELEASED",
                "Java 17 运行时基线 17.0.1：更新安全补丁与启动参数说明。", List.of());

        seedDepVersion("org.yunfan:core-lib", "1.2.0", "RELEASED", "核心基础库 1.2.0：新增事件总线优先级。", List.of());
        seedDepVersion("org.yunfan:core-lib", "1.3.0", "RELEASED", "核心基础库 1.3.0：修复配置热加载问题，兼容 1.2.x。", List.of());
        seedDepVersion("org.yunfan:core-lib", "2.0.0", "RELEASED", "核心基础库 2.0.0：不兼容 1.x 的新事件模型。", List.of());

        seedDepVersion("org.yunfan:ui-kit", "1.0.0", "RELEASED", "界面组件库 1.0.0。", List.of(
                new Rel("org.yunfan:core-lib", null, "^1.2.0", true)));
        seedDepVersion("org.yunfan:ui-kit", "1.1.0", "RELEASED", "界面组件库 1.1.0：新增深色主题与表格组件。", List.of(
                new Rel("org.yunfan:core-lib", null, "^1.2.0", true)));

        seedDepVersion("org.yunfan:world-edit", "0.5.0", "RELEASED", "世界编辑器 0.5.0：支持批量选区与撤销重做。", List.of(
                new Rel("org.yunfan:core-lib", null, ">=1.2.0 <2.0.0", true),
                new Rel("org.yunfan:ui-kit", null, "^1.0.0", false)));

        seedDepVersion("org.yunfan:legacy-bridge", "1.0.0", "RELEASED", "旧版桥接插件 1.0.0：适配核心基础库 2.x。", List.of(
                new Rel("org.yunfan:core-lib", null, "^2.0.0", true)));

        seedDepVersion("org.yunfan:audio-pack", "1.0.0", "RELEASED", "音效增强包 1.0.0：新增 20 条环境音效。", List.of());

        seedConflict("org.yunfan:world-edit", "0.5.*", "org.yunfan:audio-pack", "1.*", "ERROR",
                "世界编辑器 0.5.x 与音效增强包 1.x 的资源路径存在冲突，请二选一或升级其中一方");
    }

    private record Rel(String target, String targetVersion, String range, boolean required) {
    }

    private DepPackage ensurePackage(String ns, String name, String displayName, String category,
                                     String description, String homepage, String license) {
        String key = ns + ":" + name;
        DepPackage existing = packageMapper.selectOne(new LambdaQueryWrapper<DepPackage>()
                .eq(DepPackage::getNamespace, ns).eq(DepPackage::getName, name));
        if (existing != null) {
            packages.put(key, existing);
            return existing;
        }
        LocalDateTime now = LocalDateTime.now();
        DepPackage pkg = new DepPackage();
        pkg.setNamespace(ns);
        pkg.setName(name);
        pkg.setDisplayName(displayName);
        pkg.setCategory(category);
        pkg.setDescription(description);
        pkg.setHomepage(homepage);
        pkg.setLicense(license);
        pkg.setStatus("ACTIVE");
        pkg.setCreatedBy(userId("publisher"));
        pkg.setCreatedAt(now);
        pkg.setUpdatedAt(now);
        packageMapper.insert(pkg);
        packages.put(key, pkg);
        return pkg;
    }

    private void seedDepVersion(String coordinate, String version, String status, String notes, List<Rel> relations) throws Exception {
        DepPackage pkg = packages.get(coordinate);
        if (pkg == null) {
            throw new IllegalStateException("演示依赖包未初始化: " + coordinate);
        }
        DepVersion existing = depVersionMapper.selectOne(new LambdaQueryWrapper<DepVersion>()
                .eq(DepVersion::getPackageId, pkg.getId()).eq(DepVersion::getVersion, version));
        if (existing != null) {
            depVersions.put(coordinate + ":" + version, existing);
            return;
        }
        LocalDateTime now = LocalDateTime.now();
        DepVersion dv = new DepVersion();
        dv.setPackageId(pkg.getId());
        dv.setVersion(version);
        dv.setStatus(status);
        dv.setReleaseNotes(notes);
        dv.setPublishedAt("DRAFT".equals(status) ? null : now.minusDays(20));
        dv.setCreatedBy(userId("publisher"));
        dv.setCreatedAt(now);
        dv.setUpdatedAt(now);
        depVersionMapper.insert(dv);
        depVersions.put(coordinate + ":" + version, dv);

        String fileName = pkg.getName() + "-" + version + ".jar";
        byte[] bytes = jarBytes(fileName, "coordinate=" + coordinate + "\nversion=" + version + "\n");
        String key = "dependencies/" + dv.getId() + "/seed_" + fileName;
        storageService.put(key, bytes, "application/java-archive");
        DepFile df = new DepFile();
        df.setDepVersionId(dv.getId());
        df.setFileName(fileName);
        df.setStorageKey(key);
        df.setSize((long) bytes.length);
        df.setSha256(HashUtil.sha256(bytes));
        df.setSha1(HashUtil.sha1(bytes));
        df.setMd5(HashUtil.md5(bytes));
        df.setContentType("application/java-archive");
        df.setCreatedAt(now);
        depFileMapper.insert(df);

        List<RelationRequest> reqs = relations.stream().map(r -> new RelationRequest(
                packages.get(r.target()).getId(),
                r.targetVersion() == null ? null : depVersions.get(r.target() + ":" + r.targetVersion()).getId(),
                r.range(), r.required())).toList();
        relationService.replaceRelations(DependencyRelationService.OWNER_DEP_VERSION, dv.getId(), reqs);
    }

    private void seedConflict(String a, String rangeA, String b, String rangeB, String level, String reason) {
        DepPackage pa = packages.get(a);
        DepPackage pb = packages.get(b);
        if (pa == null || pb == null) {
            return;
        }
        Long count = conflictMapper.selectCount(new LambdaQueryWrapper<DepConflict>()
                .eq(DepConflict::getPackageAId, pa.getId()).eq(DepConflict::getPackageBId, pb.getId()));
        if (count != null && count > 0) {
            return;
        }
        DepConflict conflict = new DepConflict();
        conflict.setPackageAId(pa.getId());
        conflict.setPackageBId(pb.getId());
        conflict.setVersionRangeA(rangeA);
        conflict.setVersionRangeB(rangeB);
        conflict.setLevel(level);
        conflict.setReason(reason);
        conflict.setEnabled(1);
        conflict.setCreatedAt(LocalDateTime.now());
        conflictMapper.insert(conflict);
    }

    private void seedSoftware() throws Exception {
        AppSoftware dream = ensureSoftware("dream-client", "幻境客户端", "GAME_CLIENT",
                "面向创作与探索的客户端，提供版本、插件与界面组件解耦分发。",
                "# 幻境客户端\n\n- 纯网页管理版本与依赖，不接触本机文件\n- 支持稳定版与测试版双通道\n- 实例可锁定依赖并导出启动方案\n");
        AppSoftware note = ensureSoftware("note-flow", "轻记 · 桌面笔记", "DESKTOP_APP",
                "轻量桌面笔记应用，演示通用桌面软件的版本与依赖分发。",
                "# 轻记 · 桌面笔记\n\n基于 Java 的轻量笔记工具，演示依赖解析与可选组件分发。\n");

        seedVersion(dream, "1.0.0", "STABLE", "RELEASED", LocalDate.of(2026, 11, 18), LocalDateTime.now().minusDays(30),
                "## 幻境客户端 1.0.0\n\n首个稳定版本：\n\n- 全新启动流程，支持依赖锁定与启动预检\n- 内置世界编辑器 0.5.0\n- 修复若干界面显示问题\n",
                List.of(
                        new Rel("org.yunfan:jvm-runtime", "17.0.1", null, true),
                        new Rel("org.yunfan:core-lib", null, "^1.2.0", true),
                        new Rel("org.yunfan:world-edit", "0.5.0", null, true)
                ));
        seedVersion(dream, "1.1.0-beta.1", "BETA", "RELEASED", LocalDate.of(2026, 12, 10), LocalDateTime.now().minusDays(12),
                "## 幻境客户端 1.1.0-beta.1\n\n测试通道版本：\n\n- 升级核心基础库到 2.0.0 事件模型\n- 新增旧版桥接插件 1.0.0\n- 可选安装音效增强包\n",
                List.of(
                        new Rel("org.yunfan:jvm-runtime", "17.0.1", null, true),
                        new Rel("org.yunfan:core-lib", null, "^2.0.0", true),
                        new Rel("org.yunfan:legacy-bridge", "1.0.0", null, true),
                        new Rel("org.yunfan:audio-pack", null, "^1.0.0", false)
                ));
        seedVersion(dream, "2.0.0", "STABLE", "DRAFT", null, null,
                "## 幻境客户端 2.0.0（草稿）\n\n- 全新的模块加载器\n- 尚未提交审核，等待发布者补充更新日志与审核\n",
                List.of(
                        new Rel("org.yunfan:jvm-runtime", "17.0.1", null, true),
                        new Rel("org.yunfan:core-lib", null, "^2.0.0", true),
                        new Rel("org.yunfan:legacy-bridge", "1.0.0", null, true)
                ));

        seedVersion(note, "2.3.0", "STABLE", "RELEASED", LocalDate.of(2026, 10, 8), LocalDateTime.now().minusDays(45),
                "## 轻记 2.3.0\n\n- 支持 Markdown 笔记与双向链接\n- 升级界面组件库到 1.1.0\n",
                List.of(
                        new Rel("org.yunfan:jvm-runtime", "17.0.1", null, true),
                        new Rel("org.yunfan:core-lib", null, "^1.3.0", true),
                        new Rel("org.yunfan:ui-kit", null, "^1.0.0", true)
                ));
        seedVersion(note, "2.4.0", "STABLE", "PENDING", LocalDate.of(2026, 12, 20), null,
                "## 轻记 2.4.0\n\n- 新增全文检索与标签筛选\n- 优化大文档渲染性能\n- 依赖核心基础库 1.3.x 与界面组件库 1.1.x\n",
                List.of(
                        new Rel("org.yunfan:jvm-runtime", "17.0.1", null, true),
                        new Rel("org.yunfan:core-lib", null, "^1.3.0", true),
                        new Rel("org.yunfan:ui-kit", null, "^1.0.0", true),
                        new Rel("org.yunfan:audio-pack", null, "^1.0.0", false)
                ));
    }

    private AppSoftware ensureSoftware(String code, String name, String category, String summary, String description) {
        AppSoftware existing = softwareMapper.selectOne(new LambdaQueryWrapper<AppSoftware>().eq(AppSoftware::getCode, code));
        if (existing != null) {
            return existing;
        }
        LocalDateTime now = LocalDateTime.now();
        AppSoftware software = new AppSoftware();
        software.setCode(code);
        software.setName(name);
        software.setCategory(category);
        software.setSummary(summary);
        software.setDescription(description);
        software.setStatus("ACTIVE");
        software.setCreatedBy(userId("admin"));
        software.setCreatedAt(now);
        software.setUpdatedAt(now);
        softwareMapper.insert(software);
        return software;
    }

    private void seedVersion(AppSoftware software, String versionNo, String channel, String status,
                             LocalDate releaseDate, LocalDateTime publishedAt, String notes, List<Rel> relations) throws Exception {
        SoftwareVersion existing = versionMapper.selectOne(new LambdaQueryWrapper<SoftwareVersion>()
                .eq(SoftwareVersion::getSoftwareId, software.getId()).eq(SoftwareVersion::getVersionNo, versionNo));
        if (existing != null) {
            return;
        }
        LocalDateTime now = LocalDateTime.now();
        SoftwareVersion version = new SoftwareVersion();
        version.setSoftwareId(software.getId());
        version.setVersionNo(versionNo);
        version.setChannel(channel);
        version.setStatus(status);
        version.setReleaseNotes(notes);
        version.setReleaseDate(releaseDate);
        version.setPublishedAt(publishedAt);
        version.setPublishedBy(publishedAt == null ? null : userId("reviewer"));
        version.setCreatedBy(userId("publisher"));
        version.setUpdatedBy(userId("publisher"));
        version.setCreatedAt(now);
        version.setUpdatedAt(now);
        version.setLockVersion(0);
        versionMapper.insert(version);

        String fileName = software.getCode() + "-" + versionNo + ".jar";
        byte[] bytes = jarBytes(fileName, "software=" + software.getCode() + "\nversion=" + versionNo + "\nchannel=" + channel + "\n");
        String key = "versions/" + version.getId() + "/seed_" + fileName;
        storageService.put(key, bytes, "application/java-archive");
        VersionFile vf = new VersionFile();
        vf.setVersionId(version.getId());
        vf.setFileName(fileName);
        vf.setStorageKey(key);
        vf.setSize((long) bytes.length);
        vf.setSha256(HashUtil.sha256(bytes));
        vf.setSha1(HashUtil.sha1(bytes));
        vf.setMd5(HashUtil.md5(bytes));
        vf.setContentType("application/java-archive");
        vf.setIsPrimary(1);
        vf.setCreatedAt(now);
        versionFileMapper.insert(vf);

        List<RelationRequest> reqs = relations.stream().map(r -> new RelationRequest(
                packages.get(r.target()).getId(),
                r.targetVersion() == null ? null : depVersions.get(r.target() + ":" + r.targetVersion()).getId(),
                r.range(), r.required())).toList();
        relationService.replaceRelations(DependencyRelationService.OWNER_VERSION, version.getId(), reqs);
    }

    private Long userId(String username) {
        SysUser user = userMapper.selectOne(new LambdaQueryWrapper<SysUser>().eq(SysUser::getUsername, username));
        return user == null ? null : user.getId();
    }

    /**
     * 生成一个最小但合法的 JAR（ZIP）作为演示制品，内容确定可复现。
     */
    private byte[] jarBytes(String title, String info) throws Exception {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        try (ZipOutputStream zos = new ZipOutputStream(bos)) {
            addZipEntry(zos, "META-INF/MANIFEST.MF",
                    "Manifest-Version: 1.0\r\nImplementation-Title: " + title + "\r\nImplementation-Version: demo\r\n\r\n");
            addZipEntry(zos, "com/yunfan/demo/info.txt", info);
        }
        return bos.toByteArray();
    }

    private void addZipEntry(ZipOutputStream zos, String name, String content) throws Exception {
        ZipEntry entry = new ZipEntry(name);
        entry.setTime(1700000000000L);
        zos.putNextEntry(entry);
        zos.write(content.getBytes(StandardCharsets.UTF_8));
        zos.closeEntry();
    }
}
