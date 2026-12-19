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
     * Country codes that have an icon in the NationalityFlags resource pack, in the SAME
     * (alphabetical) order the pack's font file uses. The Nth code maps to U+E800 + N.
     * If you edit the pack, keep this list and assets/minecraft/font/default.json in sync.
     */
    private static final String PACK_CODES =
            "AD,AE,AL,AM,AR,AT,AU,AZ,BA,BD,BE,BG," +
            "BR,BY,CA,CH,CL,CN,CO,CY,CZ,DE,DK,DZ," +
            "EE,EG,ES,FI,FO,FR,GB,GE,GI,GR,HK,HR," +
            "HU,ID,IE,IL,IN,IQ,IR,IS,IT,JP,KE,KR," +
            "KW,KZ,LI,LT,LU,LV,MA,MC,MD,ME,MK,MT," +
            "MX,MY,NG,NL,NO,NZ,PE,PH,PK,PL,PT,QA," +
            "RO,RS,RU,SA,SE,SG,SI,SK,SM,TH,TN,TR," +
            "TW,UA,US,VA,VE,VN,XK,ZA";

    private static final java.util.Map<String, String> PACK_CHARS = buildPackChars();

    private static java.util.Map<String, String> buildPackChars() {
        java.util.Map<String, String> map = new java.util.HashMap<>();
        String[] codes = PACK_CODES.split(",");
        for (int i = 0; i < codes.length; i++) {
            map.put(codes[i], String.valueOf((char) (0xE800 + i)));
        }
        return map;
    }

    /**
     * The single private-use character that the resource pack draws as this country's flag,
     * or null if the pack has no flag for that code.
     */
    public static String packChar(String isoCode) {
        if (isoCode == null) {
            return null;
        }
        return PACK_CHARS.get(isoCode.toUpperCase(java.util.Locale.ROOT));
    }

    /**
     * English display name for a 2-letter code ("ID" -> "Indonesia"), or the code itself if unknown.
     */
    public static String countryName(String isoCode) {
        if (isoCode == null || isoCode.length() != 2) {
            return "Unknown";
        }
        String upper = isoCode.toUpperCase(java.util.Locale.ROOT);
        String name = java.util.Locale.of("", upper).getDisplayCountry(java.util.Locale.ENGLISH);
        return (name == null || name.isEmpty()) ? upper : name;
    }

    /**
     * Picks the right template for display.mode (PACK / EMOJI / TEXT) and fills it in.
     * PACK falls back to the TEXT format for countries the pack has no flag for.
     */
    public static String render(org.bukkit.configuration.file.FileConfiguration cfg, CountryInfo info) {
        String mode = cfg.getString("display.mode", "TEXT");
        String template;
        if ("PACK".equalsIgnoreCase(mode) && packChar(info.countryCode()) != null) {
            template = cfg.getString("display.pack-format", "&f%flagchar%&r");
        } else if ("EMOJI".equalsIgnoreCase(mode)) {
            template = cfg.getString("display.emoji-format", "%emoji%");
        } else {
            template = cfg.getString("display.text-format", "&7[&b%code%&7]");
        }
        return format(template, info);
    }

    /**
     * Replaces %code%, %country%, %emoji% and %flagchar% in a format template.
     */
    public static String format(String template, CountryInfo info) {
        if (template == null) {
            return "";
        }
        return template
                .replace("%code%", info.countryCode())
                .replace("%country%", info.countryName())
                .replace("%emoji%", toEmoji(info.countryCode()))
                .replace("%flagchar%", packChar(info.countryCode()) == null ? "" : packChar(info.countryCode()));
    }
}
