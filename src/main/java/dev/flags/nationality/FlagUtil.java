package dev.flags.nationality;

/**
 * Turns a 2-letter ISO country code into display strings.
 */
public final class FlagUtil {

    private FlagUtil() {
    }

    /**
     * Builds the Unicode "regional indicator" flag sequence for a 2-letter code,
     * e.g. "ID" -> the flag emoji sequence U+1F1EE U+1F1E9.
     *
     * Note: vanilla Java Edition's bitmap font does not render this as a flag image —
     * see the "display.mode: EMOJI" note in config.yml. This method still returns a
     * normal, well-formed emoji sequence; what the client shows depends on its font.
     */
    public static String toEmoji(String isoCode) {
        if (isoCode == null || isoCode.length() != 2) {
            return "";
        }
        String upper = isoCode.toUpperCase(java.util.Locale.ROOT);
        int base = 0x1F1E6; // regional indicator symbol letter A
        int first = base + (upper.charAt(0) - 'A');
        int second = base + (upper.charAt(1) - 'A');
        return new String(Character.toChars(first)) + new String(Character.toChars(second));
    }

    /**
     * Replaces %code%, %country% and %emoji% in a format template.
     */
    public static String format(String template, CountryInfo info) {
        if (template == null) {
            return "";
        }
        return template
                .replace("%code%", info.countryCode())
                .replace("%country%", info.countryName())
                .replace("%emoji%", toEmoji(info.countryCode()));
    }
}
