package com.example.versionplatform.distribution.resolver;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class VersionRangeTest {

    @Test
    void semverOrderingAndPrerelease() {
        assertThat(SemVer.parse("1.2.3")).isLessThan(SemVer.parse("1.3.0"));
        assertThat(SemVer.parse("1.9.9")).isLessThan(SemVer.parse("2.0.0"));
        assertThat(SemVer.parse("1.0.0-alpha")).isLessThan(SemVer.parse("1.0.0-alpha.1"));
        assertThat(SemVer.parse("1.0.0-alpha.1")).isLessThan(SemVer.parse("1.0.0-beta"));
        assertThat(SemVer.parse("1.0.0-beta")).isLessThan(SemVer.parse("1.0.0"));
        assertThat(SemVer.parse("1.1.0-beta.1")).isLessThan(SemVer.parse("1.1.0"));
        assertThat(SemVer.parse("1.2.3+build.5")).isEqualByComparingTo(SemVer.parse("1.2.3"));
    }

    @Test
    void exactVersion() {
        VersionRange range = VersionRange.parse("1.2.3");
        assertThat(range.matches("1.2.3")).isTrue();
        assertThat(range.matches("1.2.4")).isFalse();
    }

    @Test
    void caretRange() {
        VersionRange range = VersionRange.parse("^1.2.0");
        assertThat(range.matches("1.2.0")).isTrue();
        assertThat(range.matches("1.9.9")).isTrue();
        assertThat(range.matches("1.1.9")).isFalse();
        assertThat(range.matches("2.0.0")).isFalse();

        VersionRange zeroMinor = VersionRange.parse("^0.2.3");
        assertThat(zeroMinor.matches("0.2.3")).isTrue();
        assertThat(zeroMinor.matches("0.2.9")).isTrue();
        assertThat(zeroMinor.matches("0.3.0")).isFalse();

        VersionRange zeroPatch = VersionRange.parse("^0.0.3");
        assertThat(zeroPatch.matches("0.0.3")).isTrue();
        assertThat(zeroPatch.matches("0.0.4")).isFalse();
    }

    @Test
    void tildeRange() {
        VersionRange range = VersionRange.parse("~1.2.3");
        assertThat(range.matches("1.2.3")).isTrue();
        assertThat(range.matches("1.2.9")).isTrue();
        assertThat(range.matches("1.3.0")).isFalse();
    }

    @Test
    void comparatorAndWildcardRanges() {
        VersionRange between = VersionRange.parse(">=1.2.0 <2.0.0");
        assertThat(between.matches("1.2.0")).isTrue();
        assertThat(between.matches("1.9.9")).isTrue();
        assertThat(between.matches("1.1.9")).isFalse();
        assertThat(between.matches("2.0.0")).isFalse();

        VersionRange comma = VersionRange.parse(">=1.2.0, <=1.3.0");
        assertThat(comma.matches("1.3.0")).isTrue();
        assertThat(comma.matches("1.3.1")).isFalse();

        VersionRange minorWildcard = VersionRange.parse("1.2.*");
        assertThat(minorWildcard.matches("1.2.0")).isTrue();
        assertThat(minorWildcard.matches("1.2.9")).isTrue();
        assertThat(minorWildcard.matches("1.3.0")).isFalse();

        VersionRange majorWildcard = VersionRange.parse("1.*");
        assertThat(majorWildcard.matches("1.0.0")).isTrue();
        assertThat(majorWildcard.matches("1.9.9")).isTrue();
        assertThat(majorWildcard.matches("2.0.0")).isFalse();

        VersionRange any = VersionRange.parse("*");
        assertThat(any.matches("0.0.1")).isTrue();
        assertThat(any.matches("99.1.0-beta.1")).isTrue();
    }

    @Test
    void invalidRangeIsRejected() {
        assertThatThrownBy(() -> VersionRange.parse("abc")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> VersionRange.parse("^1.2")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> VersionRange.parse("")).isInstanceOf(IllegalArgumentException.class);
    }
}

