package io.tebex.util;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.tebex.requirements.Requirement;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Requirement tests for TBX_039 and TBX_078: an update is reported only for a
 * semantically newer version, and a version that cannot be compared reports
 * nothing.
 *
 * <p>The cases enumerate the ways a "newer" check goes wrong in practice: text
 * comparison ({@code 2.10} before {@code 2.9}), treating any difference as an
 * update (offering a downgrade to a development build), ignoring pre-release
 * ordering, overflowing on a long numeric part, and trusting input that is not
 * a version at all.
 */
class VersionsTest {

    @Test
    @Requirement("TBX_039")
    @DisplayName("TBX_039: a higher release is newer, at every position")
    void higherReleaseIsNewer() {
        assertTrue(Versions.isNewer("2.4.7", "2.4.6"), "patch");
        assertTrue(Versions.isNewer("2.5.0", "2.4.9"), "minor");
        assertTrue(Versions.isNewer("3.0.0", "2.99.99"), "major");
    }

    @Test
    @Requirement("TBX_039")
    @DisplayName("TBX_039: an equal or older published version is never an update")
    void equalOrOlderIsNotNewer() {
        assertFalse(Versions.isNewer("2.4.6", "2.4.6"), "equal");
        assertFalse(Versions.isNewer("2.4.6", "3.0.0"), "a development build ahead of the published one");
        assertFalse(Versions.isNewer("2.4.5", "2.4.6"), "one patch behind");
    }

    @Test
    @Requirement("TBX_039")
    @DisplayName("TBX_039: parts compare as numbers, not text")
    void partsCompareNumerically() {
        assertTrue(Versions.isNewer("2.10.0", "2.9.0"), "10 is after 9 even though '1' sorts before '9'");
        assertFalse(Versions.isNewer("2.9.0", "2.10.0"));
        assertFalse(Versions.isNewer("2.04.0", "2.4.0"), "leading zeros do not change the value");
    }

    @Test
    @Requirement("TBX_039")
    @DisplayName("TBX_039: missing trailing parts read as zero")
    void missingPartsAreZero() {
        assertFalse(Versions.isNewer("2.4", "2.4.0"));
        assertFalse(Versions.isNewer("2.4.0", "2.4"));
        assertTrue(Versions.isNewer("2.4.1", "2.4"));
        assertTrue(Versions.isNewer("3", "2.9.9"), "a single-part version is the lower boundary");
    }

    @Test
    @Requirement("TBX_039")
    @DisplayName("TBX_039: a pre-release orders before its release")
    void preReleaseOrdersBeforeRelease() {
        assertTrue(Versions.isNewer("2.4.0", "2.4.0-dev"), "the release replaces the pre-release");
        assertFalse(Versions.isNewer("2.4.0-dev", "2.4.0"), "a pre-release is not an update to its release");
        assertTrue(Versions.isNewer("2.4.0-dev", "2.3.9"), "but it is still after the previous release");
    }

    @Test
    @Requirement("TBX_039")
    @DisplayName("TBX_039: pre-release identifiers follow semantic versioning order")
    void preReleaseIdentifiersAreOrdered() {
        assertTrue(Versions.isNewer("2.4.0-beta.2", "2.4.0-beta.1"));
        assertTrue(Versions.isNewer("2.4.0-beta.11", "2.4.0-beta.2"), "numeric identifiers compare as numbers");
        assertTrue(Versions.isNewer("2.4.0-rc", "2.4.0-beta"), "alphanumeric identifiers compare as text");
        assertTrue(Versions.isNewer("2.4.0-alpha", "2.4.0-1"), "a numeric identifier orders before text");
        assertFalse(Versions.isNewer("2.4.0-1", "2.4.0-alpha"));
        assertTrue(Versions.isNewer("2.4.0-alpha.1", "2.4.0-alpha"), "more identifiers order later");
        assertFalse(Versions.isNewer("2.4.0-beta", "2.4.0-beta"));
    }

    @Test
    @Requirement("TBX_039")
    @DisplayName("TBX_039: a leading v and build metadata do not affect the order")
    void prefixAndBuildMetadataAreIgnored() {
        assertTrue(Versions.isNewer("v2.4.7", "2.4.6"));
        assertTrue(Versions.isNewer("2.4.7", "V2.4.6"));
        assertFalse(Versions.isNewer("2.4.6+build.9", "2.4.6+build.1"), "build metadata has no precedence");
        assertFalse(Versions.isNewer(" 2.4.6 ", "2.4.6"), "surrounding whitespace is ignored");
    }

    @Test
    @Requirement("TBX_039")
    @DisplayName("TBX_039: an oversized part is compared without overflowing")
    void oversizedPartsDoNotOverflow() {
        assertTrue(Versions.isNewer("99999999999999999999.0", "9999999999.0"));
        assertFalse(Versions.isNewer("9999999999.0", "99999999999999999999.0"));
    }

    @Test
    @Requirement("TBX_078")
    @DisplayName("TBX_078: a missing version on either side is never newer")
    void missingVersionIsNeverNewer() {
        // Each side independently decides the outcome: the same valid pair that is
        // newer stops being newer when either side alone is unreadable.
        assertTrue(Versions.isNewer("2.4.7", "2.4.6"));
        assertFalse(Versions.isNewer(null, "2.4.6"));
        assertFalse(Versions.isNewer("2.4.7", null));
        assertFalse(Versions.isNewer("", "2.4.6"));
        assertFalse(Versions.isNewer("2.4.7", "   "));
    }

    @Test
    @Requirement("TBX_078")
    @DisplayName("TBX_078: text that is not a version is never newer")
    void malformedVersionIsNeverNewer() {
        String[] malformed = {
            "latest", "2..4", "2.4.", ".2.4", "2.4.0-", "2.4.0-beta..1", "2.4.x", "-1.0.0",
            "<script>alert(1)</script>", "2.4.7'; DROP TABLE versions; --", "２.４.７",
        };
        for (String version : malformed) {
            assertFalse(Versions.isNewer(version, "0.0.1"), "published '" + version + "' must not be an update");
            assertFalse(Versions.isNewer("99.0.0", version), "running '" + version + "' must not get an update");
        }
    }
}
