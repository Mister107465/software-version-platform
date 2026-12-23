package com.example.versionplatform.distribution.resolver;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 语义化版本（major.minor.patch[-prerelease][+build]），支持预发布标识比较。
 */
public final class SemVer implements Comparable<SemVer> {

    private static final Pattern PATTERN = Pattern.compile(
            "^[vV]?(\\d+)\\.(\\d+)\\.(\\d+)(?:-([0-9A-Za-z.-]+))?(?:\\+([0-9A-Za-z.-]+))?$");

    private final String raw;
    private final int major;
    private final int minor;
    private final int patch;
    private final List<String> prerelease;

    private SemVer(String raw, int major, int minor, int patch, List<String> prerelease) {
        this.raw = raw;
        this.major = major;
        this.minor = minor;
        this.patch = patch;
        this.prerelease = prerelease;
    }

    public static SemVer parse(String text) {
        if (text == null) {
            throw new IllegalArgumentException("版本号不能为空");
        }
        Matcher m = PATTERN.matcher(text.trim());
        if (!m.matches()) {
            throw new IllegalArgumentException("无法解析版本号: " + text);
        }
        int major = Integer.parseInt(m.group(1));
        int minor = Integer.parseInt(m.group(2));
        int patch = Integer.parseInt(m.group(3));
        List<String> pre = new ArrayList<>();
        if (m.group(4) != null && !m.group(4).isEmpty()) {
            for (String part : m.group(4).split("\\.")) {
                if (part.isEmpty()) {
                    throw new IllegalArgumentException("无法解析版本号: " + text);
                }
                pre.add(part);
            }
        }
        return new SemVer(text.trim(), major, minor, patch, List.copyOf(pre));
    }

    public static SemVer of(int major, int minor, int patch) {
        return new SemVer(major + "." + minor + "." + patch, major, minor, patch, List.of());
    }

    public int getMajor() {
        return major;
    }

    public int getMinor() {
        return minor;
    }

    public int getPatch() {
        return patch;
    }

    public boolean isPrerelease() {
        return !prerelease.isEmpty();
    }

    public String getRaw() {
        return raw;
    }

    @Override
    public int compareTo(SemVer other) {
        if (major != other.major) return Integer.compare(major, other.major);
        if (minor != other.minor) return Integer.compare(minor, other.minor);
        if (patch != other.patch) return Integer.compare(patch, other.patch);
        if (prerelease.isEmpty() && other.prerelease.isEmpty()) return 0;
        if (prerelease.isEmpty()) return 1;
        if (other.prerelease.isEmpty()) return -1;
        int len = Math.max(prerelease.size(), other.prerelease.size());
        for (int i = 0; i < len; i++) {
            if (i >= prerelease.size()) return -1;
            if (i >= other.prerelease.size()) return 1;
            String a = prerelease.get(i);
            String b = other.prerelease.get(i);
            boolean an = isNumeric(a);
            boolean bn = isNumeric(b);
            int cmp;
            if (an && bn) {
                cmp = Long.compare(parseLong(a), parseLong(b));
            } else if (an) {
                cmp = -1;
            } else if (bn) {
                cmp = 1;
            } else {
                cmp = a.compareTo(b);
            }
            if (cmp != 0) return cmp;
        }
        return 0;
    }

    private static boolean isNumeric(String s) {
        for (int i = 0; i < s.length(); i++) {
            if (!Character.isDigit(s.charAt(i))) return false;
        }
        return !s.isEmpty();
    }

    private static long parseLong(String s) {
        try {
            return Long.parseLong(s);
        } catch (NumberFormatException e) {
            return Long.MAX_VALUE;
        }
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof SemVer semVer)) return false;
        return compareTo(semVer) == 0;
    }

    @Override
    public int hashCode() {
        return Objects.hash(major, minor, patch, prerelease);
    }

    @Override
    public String toString() {
        return raw;
    }
}

