package com.example.versionplatform.instance.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.versionplatform.common.BusinessException;
import com.example.versionplatform.instance.dto.InstanceDtos.ConfigItemVO;
import com.example.versionplatform.instance.entity.InstanceConfigItem;
import com.example.versionplatform.instance.mapper.InstanceConfigItemMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class InstanceConfigService {

    public record ConfigDef(String key, String label, String type, String defaultValue, List<String> options,
                            Double min, Double max, String description) {
    }

    public static final List<ConfigDef> DEFS = List.of(
            new ConfigDef("maxMemoryMb", "最大内存", "NUMBER", "2048", null, 512d, 65536d, "JVM 最大堆内存（MB），必须不小于最小内存"),
            new ConfigDef("minMemoryMb", "最小内存", "NUMBER", "512", null, 256d, 65536d, "JVM 初始堆内存（MB）"),
            new ConfigDef("mainClass", "主类入口", "STRING", "com.yunfan.Launcher", null, null, null, "导出启动命令时使用的主类全限定名，例如 com.yunfan.Launcher"),
            new ConfigDef("jvmArgs", "JVM 参数", "STRING", "", null, null, null, "以空格分隔的 JVM 参数，例如 -XX:+UseG1GC；不支持换行"),
            new ConfigDef("programArgs", "程序参数", "STRING", "", null, null, null, "以空格分隔传给程序的参数，例如 --debug；导出脚本时会自动转义"),
            new ConfigDef("windowWidth", "窗口宽度", "NUMBER", "1280", null, 320d, 7680d, "窗口宽度（像素）"),
            new ConfigDef("windowHeight", "窗口高度", "NUMBER", "720", null, 240d, 4320d, "窗口高度（像素）"),
            new ConfigDef("language", "界面语言", "ENUM", "zh_CN", List.of("zh_CN", "en_US"), null, null, "客户端界面语言"),
            new ConfigDef("fullscreen", "全屏启动", "BOOLEAN", "false", null, null, null, "是否以全屏模式启动")
    );

    private final InstanceConfigItemMapper configMapper;

    public List<ConfigItemVO> listConfig(Long instanceId) {
        Map<String, String> overrides = overrides(instanceId);
        List<ConfigItemVO> list = new ArrayList<>();
        for (ConfigDef def : DEFS) {
            String override = overrides.get(def.key());
            list.add(new ConfigItemVO(def.key(), def.label(), def.type(),
                    override == null ? def.defaultValue() : override, def.defaultValue(),
                    override != null, def.options(), def.min(), def.max(), def.description()));
        }
        return list;
    }

    public Map<String, String> overrides(Long instanceId) {
        Map<String, String> map = new LinkedHashMap<>();
        for (InstanceConfigItem item : configMapper.selectList(new LambdaQueryWrapper<InstanceConfigItem>()
                .eq(InstanceConfigItem::getInstanceId, instanceId))) {
            map.put(item.getConfigKey(), item.getConfigValue() == null ? "" : item.getConfigValue());
        }
        return map;
    }

    public Map<String, String> effectiveValues(Long instanceId) {
        Map<String, String> values = new LinkedHashMap<>();
        for (ConfigDef def : DEFS) {
            values.put(def.key(), def.defaultValue());
        }
        values.putAll(overrides(instanceId));
        return values;
    }

    @Transactional
    public List<ConfigItemVO> saveConfig(Long instanceId, Map<String, String> values, Long userId) {
        Map<String, String> changes = values == null ? Map.of() : values;
        for (String key : changes.keySet()) {
            if (def(key) == null) {
                throw BusinessException.badRequest("未知配置项：" + key);
            }
        }
        Map<String, String> merged = new LinkedHashMap<>(effectiveValues(instanceId));
        for (Map.Entry<String, String> entry : changes.entrySet()) {
            ConfigDef def = def(entry.getKey());
            if (entry.getValue() == null) {
                merged.put(def.key(), def.defaultValue());
            } else {
                merged.put(def.key(), normalize(def, entry.getValue()));
            }
        }
        validateMerged(merged);

        // 只保存与默认值不同的覆盖项，清空即恢复默认
        Map<String, String> newOverrides = new LinkedHashMap<>();
        for (ConfigDef def : DEFS) {
            String value = merged.get(def.key());
            if (!Objects.equals(value, def.defaultValue())) {
                newOverrides.put(def.key(), value);
            }
        }
        configMapper.delete(new LambdaQueryWrapper<InstanceConfigItem>().eq(InstanceConfigItem::getInstanceId, instanceId));
        LocalDateTime now = LocalDateTime.now();
        for (Map.Entry<String, String> entry : newOverrides.entrySet()) {
            ConfigDef def = def(entry.getKey());
            InstanceConfigItem item = new InstanceConfigItem();
            item.setInstanceId(instanceId);
            item.setConfigKey(def.key());
            item.setConfigValue(entry.getValue());
            item.setValueType(def.type());
            item.setUpdatedBy(userId);
            item.setUpdatedAt(now);
            configMapper.insert(item);
        }
        return listConfig(instanceId);
    }

    @Transactional
    public List<ConfigItemVO> reset(Long instanceId) {
        configMapper.delete(new LambdaQueryWrapper<InstanceConfigItem>().eq(InstanceConfigItem::getInstanceId, instanceId));
        return listConfig(instanceId);
    }

    /**
     * 校验当前生效配置是否合法，返回错误列表（供启动预检汇总）。
     */
    public List<String> validateEffective(Long instanceId) {
        try {
            validateMerged(effectiveValues(instanceId));
            return List.of();
        } catch (BusinessException e) {
            return List.of(e.getMessage());
        }
    }

    private void validateMerged(Map<String, String> merged) {
        for (ConfigDef def : DEFS) {
            String value = merged.get(def.key());
            if (value == null) {
                throw BusinessException.badRequest("配置项「" + def.label() + "」不能为空");
            }
            normalize(def, value);
        }
        long maxMem = Long.parseLong(merged.get("maxMemoryMb"));
        long minMem = Long.parseLong(merged.get("minMemoryMb"));
        if (maxMem < minMem) {
            throw BusinessException.badRequest("最大内存（" + maxMem + "MB）不能小于最小内存（" + minMem + "MB）");
        }
    }

    private String normalize(ConfigDef def, String raw) {
        String value = raw.trim();
        if (value.indexOf('\n') >= 0 || value.indexOf('\r') >= 0 || value.indexOf('\0') >= 0) {
            throw BusinessException.badRequest("配置项「" + def.label() + "」不能包含换行或控制字符");
        }
        switch (def.type()) {
            case "NUMBER" -> {
                long number;
                try {
                    number = Long.parseLong(value);
                } catch (NumberFormatException e) {
                    throw BusinessException.badRequest("配置项「" + def.label() + "」必须是整数");
                }
                if (def.min() != null && number < def.min()) {
                    throw BusinessException.badRequest("配置项「" + def.label() + "」不能小于 " + def.min().longValue());
                }
                if (def.max() != null && number > def.max()) {
                    throw BusinessException.badRequest("配置项「" + def.label() + "」不能大于 " + def.max().longValue());
                }
                return String.valueOf(number);
            }
            case "BOOLEAN" -> {
                String lower = value.toLowerCase(Locale.ROOT);
                if (!"true".equals(lower) && !"false".equals(lower)) {
                    throw BusinessException.badRequest("配置项「" + def.label() + "」只能是 true 或 false");
                }
                return lower;
            }
            case "ENUM" -> {
                if (def.options() == null || !def.options().contains(value)) {
                    throw BusinessException.badRequest("配置项「" + def.label() + "」取值不在允许范围：" + (def.options() == null ? "" : String.join("、", def.options())));
                }
                return value;
            }
            default -> {
                if (value.length() > 2000) {
                    throw BusinessException.badRequest("配置项「" + def.label() + "」长度不能超过 2000 个字符");
                }
                if ("mainClass".equals(def.key()) && !value.matches("^[A-Za-z_$][A-Za-z0-9_$]*(\\.[A-Za-z_$][A-Za-z0-9_$]*)*$")) {
                    throw BusinessException.badRequest("配置项「主类入口」格式不正确，应为类似 com.yunfan.Launcher 的全限定类名");
                }
                return value;
            }
        }
    }

    private ConfigDef def(String key) {
        return DEFS.stream().filter(d -> d.key().equals(key)).findFirst().orElse(null);
    }
}
