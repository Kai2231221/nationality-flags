package dev.flags.nationality;

import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.OfflinePlayer;
import org.jetbrains.annotations.NotNull;

/**
 * Exposes:
 *   %nationalityflag_flag%     -> formatted tag using display.mode from config
 *   %nationalityflag_code%     -> raw 2-letter ISO code, e.g. "ID"
 *   %nationalityflag_country%  -> full country name, e.g. "Indonesia"
 *   %nationalityflag_emoji%    -> raw unicode flag sequence regardless of display.mode
 *
 * This is the recommended way to show the flag if you already run a tab-list /
 * nametag plugin (TAB, NametagEdit, Deluxe*, etc) — just drop one of the
 * placeholders above into that plugin's own format string.
 */
public final class NationalityPlaceholderExpansion extends PlaceholderExpansion {

    private final NationalityFlagsPlugin plugin;
    private final PlayerConnectionListener listener;

    public NationalityPlaceholderExpansion(NationalityFlagsPlugin plugin, PlayerConnectionListener listener) {
        this.plugin = plugin;
        this.listener = listener;
    }

    @Override
    public @NotNull String getIdentifier() {
        return "nationalityflag";
    }

    @Override
    public @NotNull String getAuthor() {
        return "you";
    }

    @Override
    public @NotNull String getVersion() {
        return plugin.getDescription().getVersion();
    }

    @Override
    public boolean persist() {
        return true;
    }

    @Override
    public String onRequest(OfflinePlayer player, @NotNull String params) {
        if (player == null) {
            return "";
        }
        CountryInfo info = listener.getCached(player.getUniqueId());
        if (info == null) {
            info = CountryInfo.fallback(
                    plugin.getConfig().getString("geoip.fallback-code", "UN"),
                    plugin.getConfig().getString("geoip.fallback-name", "Unknown"));
        }

        return switch (params.toLowerCase(java.util.Locale.ROOT)) {
            case "code" -> info.countryCode();
            case "country" -> info.countryName();
            case "emoji" -> FlagUtil.toEmoji(info.countryCode());
            case "flag" -> {
                String mode = plugin.getConfig().getString("display.mode", "TEXT");
                String template = "EMOJI".equalsIgnoreCase(mode)
                        ? plugin.getConfig().getString("display.emoji-format", "%emoji%")
                        : plugin.getConfig().getString("display.text-format", "&7[&b%code%&7]");
                yield FlagUtil.format(template, info);
            }
            default -> null;
        };
    }
}
