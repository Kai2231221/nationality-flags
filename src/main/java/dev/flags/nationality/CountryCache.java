package dev.flags.nationality;

import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * In-memory + on-disk cache of UUID -> (last IP, CountryInfo).
 * Keeping it on disk means a server restart doesn't immediately re-hit the
 * geolocation API for every returning player.
 */
public final class CountryCache {

    private record Entry(String lastIp, CountryInfo info) {
    }

    private final Map<UUID, Entry> entries = new ConcurrentHashMap<>();
    private final File file;
    private final File overrideFile;
    private final Logger logger;

    /** Manually-set countries (admin command). These always beat the IP lookup. */
    private final Map<UUID, String> overrides = new ConcurrentHashMap<>();

    public CountryCache(File dataFolder, Logger logger) {
        this.file = new File(dataFolder, "country-cache.yml");
        this.overrideFile = new File(dataFolder, "country-overrides.yml");
        this.logger = logger;
    }

    public synchronized void load() {
        loadOverrides();
        if (!file.exists()) {
            return;
        }
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        for (String key : yaml.getKeys(false)) {
            try {
                UUID uuid = UUID.fromString(key);
                String ip = yaml.getString(key + ".ip", "");
                String code = yaml.getString(key + ".code", "UN");
                String name = yaml.getString(key + ".name", "Unknown");
                long at = yaml.getLong(key + ".at", 0L);
                boolean fallback = yaml.getBoolean(key + ".fallback", false);
                entries.put(uuid, new Entry(ip, new CountryInfo(code, name, at, fallback)));
            } catch (IllegalArgumentException ignored) {
                // malformed key, skip it
            }
        }
    }

    public synchronized void saveAsync() {
        YamlConfiguration yaml = new YamlConfiguration();
        for (Map.Entry<UUID, Entry> e : entries.entrySet()) {
            String key = e.getKey().toString();
            yaml.set(key + ".ip", e.getValue().lastIp());
            yaml.set(key + ".code", e.getValue().info().countryCode());
            yaml.set(key + ".name", e.getValue().info().countryName());
            yaml.set(key + ".at", e.getValue().info().lookedUpAt());
            yaml.set(key + ".fallback", e.getValue().info().fallback());
        }
        try {
            yaml.save(file);
        } catch (IOException ex) {
            logger.log(Level.WARNING, "Could not save country-cache.yml", ex);
        }
    }

    private void loadOverrides() {
        if (!overrideFile.exists()) {
            return;
        }
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(overrideFile);
        for (String key : yaml.getKeys(false)) {
            try {
                String code = yaml.getString(key, "");
                if (code != null && code.length() == 2) {
                    overrides.put(UUID.fromString(key), code.toUpperCase(java.util.Locale.ROOT));
                }
            } catch (IllegalArgumentException ignored) {
                // malformed key, skip it
            }
        }
    }

    private synchronized void saveOverrides() {
        YamlConfiguration yaml = new YamlConfiguration();
        for (Map.Entry<UUID, String> e : overrides.entrySet()) {
            yaml.set(e.getKey().toString(), e.getValue());
        }
        try {
            yaml.save(overrideFile);
        } catch (IOException ex) {
            logger.log(Level.WARNING, "Could not save country-overrides.yml", ex);
        }
    }

    /** The manually-set country code for this player, or null if there is none. */
    public String getOverride(UUID uuid) {
        return overrides.get(uuid);
    }

    public void setOverride(UUID uuid, String code) {
        overrides.put(uuid, code);
        saveOverrides();
    }

    public void clearOverride(UUID uuid) {
        if (overrides.remove(uuid) != null) {
            saveOverrides();
        }
    }

    /** Returns the cached result only if it's for the same IP and not expired. */
    public CountryInfo getFresh(UUID uuid, String ip, long ttlMillis) {
        Entry e = entries.get(uuid);
        if (e == null || !e.lastIp().equals(ip)) {
            return null;
        }
        if (e.info().isExpired(ttlMillis)) {
            return null;
        }
        return e.info();
    }

    public void put(UUID uuid, String ip, CountryInfo info) {
        entries.put(uuid, new Entry(ip, info));
    }
}
