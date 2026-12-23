package com.example.versionplatform.distribution.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.versionplatform.common.BusinessException;
import com.example.versionplatform.distribution.dto.TicketDtos.SourceSaveRequest;
import com.example.versionplatform.distribution.entity.DistSource;
import com.example.versionplatform.distribution.mapper.DistSourceMapper;
import com.example.versionplatform.system.service.AuditService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class DistSourceService {

    private final DistSourceMapper sourceMapper;
    private final AuditService auditService;

    public List<DistSource> listAll() {
        return sourceMapper.selectList(new LambdaQueryWrapper<DistSource>()
                .orderByAsc(DistSource::getPriority).orderByAsc(DistSource::getId));
    }

    public List<DistSource> listEnabled() {
        return sourceMapper.selectList(new LambdaQueryWrapper<DistSource>()
                .eq(DistSource::getStatus, "ENABLED")
                .orderByAsc(DistSource::getPriority).orderByAsc(DistSource::getId));
    }

    @Transactional
    public DistSource create(SourceSaveRequest request) {
        LocalDateTime now = LocalDateTime.now();
        DistSource source = new DistSource();
        apply(source, request);
        source.setCreatedAt(now);
        source.setUpdatedAt(now);
        sourceMapper.insert(source);
        auditService.record("source", "create", "dist-source", source.getId(), "新建分发源 " + source.getName());
        return source;
    }

    @Transactional
    public DistSource update(Long id, SourceSaveRequest request) {
        DistSource source = requireSource(id);
        apply(source, request);
        source.setUpdatedAt(LocalDateTime.now());
        sourceMapper.updateById(source);
        auditService.record("source", "update", "dist-source", id, "编辑分发源 " + source.getName());
        return source;
    }

    @Transactional
    public void delete(Long id) {
        DistSource source = requireSource(id);
        sourceMapper.deleteById(id);
        auditService.record("source", "delete", "dist-source", id, "删除分发源 " + source.getName());
    }

    @Transactional
    public DistSource checkHealth(Long id) {
        DistSource source = requireSource(id);
        boolean ok;
        if ("LOCAL".equals(source.getType())) {
            ok = true;
        } else if (!StringUtils.hasText(source.getBaseUrl())) {
            ok = false;
        } else {
            try {
                HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();
                HttpRequest request = HttpRequest.newBuilder(URI.create(source.getBaseUrl()))
                        .timeout(Duration.ofSeconds(4))
                        .method("HEAD", HttpRequest.BodyPublishers.noBody()).build();
                HttpResponse<Void> response = client.send(request, HttpResponse.BodyHandlers.discarding());
                ok = response.statusCode() >= 200 && response.statusCode() < 500;
            } catch (Exception e) {
                ok = false;
            }
        }
        source.setLastHealthAt(LocalDateTime.now());
        source.setLastHealthOk(ok ? 1 : 0);
        source.setUpdatedAt(LocalDateTime.now());
        sourceMapper.updateById(source);
        auditService.record("source", "health-check", "dist-source", id, "健康检查结果：" + (ok ? "可用" : "不可用"));
        return source;
    }

    private void apply(DistSource source, SourceSaveRequest request) {
        source.setName(request.name().trim());
        source.setType(request.type());
        source.setBaseUrl(StringUtils.hasText(request.baseUrl()) ? request.baseUrl().trim() : null);
        source.setBucket(StringUtils.hasText(request.bucket()) ? request.bucket().trim() : null);
        source.setPriority(request.priority());
        source.setStatus(request.status());
        if (!"LOCAL".equals(request.type()) && !StringUtils.hasText(request.baseUrl())) {
            throw BusinessException.badRequest("非本地类型分发源需要填写访问地址");
        }
    }

    private DistSource requireSource(Long id) {
        DistSource source = sourceMapper.selectById(id);
        if (source == null) {
            throw BusinessException.notFound("分发源不存在");
        }
        return source;
    }
}

