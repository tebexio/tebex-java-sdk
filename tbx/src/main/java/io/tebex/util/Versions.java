package io.tebex.util;

/**
 * Compares plugin version strings by precedence rather than by text (TBX_039).
 *
 * <p>Tebex reports the most recently <em>published</em> version of a plugin,
 * which is not always the highest: a server running a pre-release or a build
 * ahead of the published one would be told to "update" to an older version by
 * a plain inequality check. Ordering follows Semantic Versioning: numeric
 * dot-separated parts compared as numbers, missing trailing parts read as zero
 * (so {@code 2.4} equals {@code 2.4.0}), a pre-release ({@code 2.4.0-dev})
 * ordered before its release, and build metadata after {@code +} ignored. A
 * leading {@code v} is tolerated.
 *
 * <p>A version that cannot be read this way is never reported as newer: an
 * update notice is advisory, and a wrong one is worse than none.
 */
public final class Versions {

    /** Not instantiable: this is a holder for static version helpers. */
    private Versions() {
    }

    /**
     * Returns whether {@code candidate} is a strictly newer version than
     * {@code current}.
     *
     * @param candidate the version that might be newer, such as the published one
     * @param current   the version currently running
     * @return {@code true} only if both versions can be read and
     *         {@code candidate} orders after {@code current}
     */
    public static boolean isNewer(String candidate, String current) {
        Parsed newer = Parsed.of(candidate);
        Parsed running = Parsed.of(current);
        return newer != null && running != null && newer.compareTo(running) > 0;
    }

    /**
     * Compares two strings of ASCII digits numerically without parsing them into a
     * fixed-width number, so an oversized part cannot overflow.
     *
     * @param left  a non-empty string of digits
     * @param right a non-empty string of digits
     * @return a negative number, zero, or a positive number as {@code left} is
     *         less than, equal to, or greater than {@code right}
     */
    private static int compareDigits(String left, String right) {
        String a = stripLeadingZeros(left);
        String b = stripLeadingZeros(right);
        if (a.length() != b.length()) {
            return a.length() < b.length() ? -1 : 1;
        }
        return a.compareTo(b);
    }

    /**
     * Removes leading zeros, keeping a single zero for an all-zero value.
     *
     * @param digits a non-empty string of digits
     * @return the digits without leading zeros
     */
    private static String stripLeadingZeros(String digits) {
        int start = 0;
        while (start < digits.length() - 1 && digits.charAt(start) == '0') {
            start++;
        }
        return digits.substring(start);
    }

    /**
     * Returns whether a string is non-empty and made only of ASCII digits.
     *
     * @param text the string to check
     * @return {@code true} if every character is {@code 0}-{@code 9}
     */
    private static boolean isDigits(String text) {
        if (text.isEmpty()) {
            return false;
        }
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c < '0' || c > '9') {
                return false;
            }
        }
        return true;
    }

    /** A version split into its release parts and optional pre-release parts. */
    private static final class Parsed implements Comparable<Parsed> {

        private final String[] release;
        private final String[] preRelease;

        /**
         * Creates a parsed version.
         *
         * @param release    the numeric release parts
         * @param preRelease the pre-release identifiers, or {@code null} for a release
         */
        private Parsed(String[] release, String[] preRelease) {
            this.release = release;
            this.preRelease = preRelease;
        }

        /**
         * Reads a version string.
         *
         * @param version the version, may be {@code null}
         * @return the parsed version, or {@code null} if it cannot be read
         */
        static Parsed of(String version) {
            if (version == null) {
                return null;
            }
            String text = version.trim();
            if (text.startsWith("v") || text.startsWith("V")) {
                text = text.substring(1);
            }
            int build = text.indexOf('+');
            if (build >= 0) {
                text = text.substring(0, build);
            }

            String[] preRelease = null;
            int dash = text.indexOf('-');
            if (dash >= 0) {
                preRelease = text.substring(dash + 1).split("\\.", -1);
                text = text.substring(0, dash);
                for (String identifier : preRelease) {
                    if (identifier.isEmpty()) {
                        return null;
                    }
                }
            }

            String[] release = text.split("\\.", -1);
            for (String part : release) {
                if (!isDigits(part)) {
                    return null;
                }
            }
            return new Parsed(release, preRelease);
        }

        /**
         * Orders two versions by precedence.
         *
         * @param other the version to compare against
         * @return a negative number, zero, or a positive number as this version
         *         orders before, the same as, or after {@code other}
         */
        @Override
        public int compareTo(Parsed other) {
            int parts = Math.max(release.length, other.release.length);
            for (int i = 0; i < parts; i++) {
                String mine = i < release.length ? release[i] : "0";
                String theirs = i < other.release.length ? other.release[i] : "0";
                int result = compareDigits(mine, theirs);
                if (result != 0) {
                    return result;
                }
            }

            // Equal releases: a pre-release orders before the release itself.
            if (preRelease == null || other.preRelease == null) {
                if (preRelease == other.preRelease) {
                    return 0;
                }
                return preRelease == null ? 1 : -1;
            }

            int identifiers = Math.min(preRelease.length, other.preRelease.length);
            for (int i = 0; i < identifiers; i++) {
                int result = compareIdentifier(preRelease[i], other.preRelease[i]);
                if (result != 0) {
                    return result;
                }
            }
            return Integer.compare(preRelease.length, other.preRelease.length);
        }

        /**
         * Orders two pre-release identifiers: numeric ones numerically and before
         * any alphanumeric one, alphanumeric ones by their ASCII text.
         *
         * @param left  an identifier
         * @param right an identifier
         * @return the ordering of {@code left} relative to {@code right}
         */
        private static int compareIdentifier(String left, String right) {
            boolean leftNumeric = isDigits(left);
            boolean rightNumeric = isDigits(right);
            if (leftNumeric && rightNumeric) {
                return compareDigits(left, right);
            }
            if (leftNumeric != rightNumeric) {
                return leftNumeric ? -1 : 1;
            }
            return left.compareTo(right);
        }
    }
}
