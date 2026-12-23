package com.example.versionplatform.distribution.resolver;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 版本约束表达式（课程项目约定子集）：
 * 精确 "1.2.3"、兼容 "^1.2.3"、近似 "~1.2.3"、比较 ">=1.2.0 <2.0.0"、
 * 通配 "1.2.*" / "1.*" / "*"；多个比较符以空格或逗号分隔表示同时满足。
 */
public final class VersionRange {

    private static final Pattern COMPARATOR = Pattern.compile("^(>=|<=|>|<|=|\\^|~)?(.+)$");
    private static final Pattern PARTIAL = Pattern.compile("^[vV]?(\\d+)(?:\\.(\\d+|[xX*]))?(?:\\.(\\d+|[xX*]))?$");

    private final String expression;
    private final List<Predicate<SemVer>> conditions;

    private VersionRange(String expression, List<Predicate<SemVer>> conditions) {
        this.expression = expression;
        this.conditions = conditions;
    }

    public String getExpression() {
        return expression;
    }

    public boolean matches(SemVer version) {
        for (Predicate<SemVer> condition : conditions) {
            if (!condition.test(version)) {
                return false;
            }
        }
        return true;
    }

    public boolean matches(String versionText) {
        return matches(SemVer.parse(versionText));
    }

    public static VersionRange parse(String expression) {
        if (expression == null || expression.isBlank()) {
            throw new IllegalArgumentException("版本范围不能为空");
        }
        String expr = expression.trim();
        String[] tokens = expr.split("\\s*,\\s*|\\s+");
        List<Predicate<SemVer>> conditions = new ArrayList<>();
        for (String token : tokens) {
            if (token.isBlank()) {
                continue;
            }
            conditions.addAll(parseToken(token));
        }
        if (conditions.isEmpty()) {
            throw new IllegalArgumentException("无法解析版本范围: " + expression);
        }
        return new VersionRange(expr, List.copyOf(conditions));
    }

    private static List<Predicate<SemVer>> parseToken(String token) {
        if ("*".equals(token) || "x".equalsIgnoreCase(token) || "X".equals(token)) {
            return List.of(v -> true);
        }
        Matcher cm = COMPARATOR.matcher(token);
        if (!cm.matches()) {
            throw new IllegalArgumentException("无法解析版本范围: " + token);
        }
        String op = cm.group(1);
        String versionPart = cm.group(2).trim();
        try {
            if (op == null) {
                if (isPartial(versionPart)) {
                    return wildcard(versionPart);
                }
                SemVer exact = SemVer.parse(versionPart);
                return List.of(v -> v.compareTo(exact) == 0);
            }
            if ("^".equals(op)) {
                SemVer base = SemVer.parse(versionPart);
                SemVer upper;
                if (base.getMajor() > 0) {
                    upper = SemVer.of(base.getMajor() + 1, 0, 0);
                } else if (base.getMinor() > 0) {
                    upper = SemVer.of(0, base.getMinor() + 1, 0);
                } else {
                    upper = SemVer.of(0, 0, base.getPatch() + 1);
                }
                return List.of(v -> v.compareTo(base) >= 0 && v.compareTo(upper) < 0);
            }
            if ("~".equals(op)) {
                SemVer base = SemVer.parse(versionPart);
                SemVer upper = SemVer.of(base.getMajor(), base.getMinor() + 1, 0);
                return List.of(v -> v.compareTo(base) >= 0 && v.compareTo(upper) < 0);
            }
            SemVer target = parseLoose(versionPart);
            return switch (op) {
                case ">=" -> List.of(v -> v.compareTo(target) >= 0);
                case ">" -> List.of(v -> v.compareTo(target) > 0);
                case "<=" -> List.of(v -> v.compareTo(target) <= 0);
                case "<" -> List.of(v -> v.compareTo(target) < 0);
                case "=" -> List.of(v -> v.compareTo(target) == 0);
                default -> throw new IllegalArgumentException("无法解析版本范围: " + token);
            };
        } catch (IllegalArgumentException e) {
            if (e.getMessage() != null && e.getMessage().startsWith("无法解析版本范围")) {
                throw e;
            }
            throw new IllegalArgumentException("无法解析版本范围: " + token);
        }
    }

    private static boolean isPartial(String text) {
        return text.contains("*") || text.contains("x") || text.contains("X") || PARTIAL.matcher(text).matches();
    }

    private static List<Predicate<SemVer>> wildcard(String pattern) {
        Matcher m = PARTIAL.matcher(pattern.trim());
        if (!m.matches()) {
            throw new IllegalArgumentException("无法解析版本范围: " + pattern);
        }
        int major = Integer.parseInt(m.group(1));
        String minorGroup = m.group(2);
        String patchGroup = m.group(3);
        boolean minorWild = minorGroup == null || minorGroup.equals("*") || minorGroup.equalsIgnoreCase("x");
        boolean patchWild = patchGroup == null || patchGroup.equals("*") || patchGroup.equalsIgnoreCase("x");
        if (minorWild && patchWild) {
            SemVer lower = SemVer.of(major, 0, 0);
            SemVer upper = SemVer.of(major + 1, 0, 0);
            return List.of(v -> v.compareTo(lower) >= 0 && v.compareTo(upper) < 0);
        }
        int minor = Integer.parseInt(minorGroup);
        if (patchWild) {
            SemVer lower = SemVer.of(major, minor, 0);
            SemVer upper = SemVer.of(major, minor + 1, 0);
            return List.of(v -> v.compareTo(lower) >= 0 && v.compareTo(upper) < 0);
        }
        SemVer exact = SemVer.of(major, minor, Integer.parseInt(patchGroup));
        return List.of(v -> v.compareTo(exact) == 0);
    }

    private static SemVer parseLoose(String text) {
        String t = text.trim();
        try {
            return SemVer.parse(t);
        } catch (IllegalArgumentException ignored) {
            // 支持 >=1.2 这样的简写
            Matcher m = Pattern.compile("^[vV]?(\\d+)(?:\\.(\\d+|[xX*]))?(?:\\.(\\d+|[xX*]))?$").matcher(t);
            if (m.matches()) {
                int major = Integer.parseInt(m.group(1));
                int minor = m.group(2) == null || m.group(2).matches("[xX*]") ? 0 : Integer.parseInt(m.group(2));
                int patch = m.group(3) == null || m.group(3).matches("[xX*]") ? 0 : Integer.parseInt(m.group(3));
                return SemVer.of(major, minor, patch);
            }
            throw new IllegalArgumentException("无法解析版本: " + text);
        }
    }
}
