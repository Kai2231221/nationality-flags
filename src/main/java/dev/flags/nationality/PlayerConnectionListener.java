package dev.flags.nationality;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;

import java.net.InetAddress;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicReference;

public final class PlayerConnectionListener implements Listener {

    private final NationalityFlagsPlugin plugin;
    private final CountryCache cache;
    private final AtomicReference<GeoLookupService> geoService;
    private final Executor ioExecutor;

    /** Settled results for currently-online players, for the placeholder expansion / command / standalone mode. */
    private final Map<UUID, CountryInfo> online = new ConcurrentHashMap<>();

    /** In-flight lookups, so a join that arrives before pre-login finished reuses the same call instead of firing a second one. */
    private final Map<UUID, CompletableFuture<CountryInfo>> inFlight = new ConcurrentHashMap<>();

    public PlayerConnectionListener(NationalityFlagsPlugin plugin, CountryCache cache,
                                     AtomicReference<GeoLookupService> geoService, Executor ioExecutor) {
        this.plugin = plugin;
        this.cache = cache;
        this.geoService = geoService;
        this.ioExecutor = ioExecutor;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPreLogin(AsyncPlayerPreLoginEvent event) {
        UUID uuid = event.getUniqueId();
        InetAddress address = event.getAddress();
        startLookup(uuid, address);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        UUID uuid = player.getUniqueId();

        CountryInfo known = online.get(uuid);
        if (known != null) {
            applyStandalone(player, known);
            return;
        }

        // Pre-login should already have started this; only start a fresh one if, for
        // some reason, it didn't (e.g. a plugin cancelled/replayed the login sequence).
        InetAddress address = player.getAddress() != null ? player.getAddress().getAddress() : null;
        CompletableFuture<CountryInfo> future = inFlight.computeIfAbsent(uuid, u -> resolve(u, address));
        future.thenAccept(info -> Bukkit.getScheduler().runTask(plugin, () -> applyStandalone(player, info)));
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        UUID uuid = event.getPlayer().getUniqueId();
        online.remove(uuid);
        inFlight.remove(uuid);
    }

    private void startLookup(UUID uuid, InetAddress address) {
        CompletableFuture<CountryInfo> future = inFlight.computeIfAbsent(uuid, u -> resolve(u, address));
        future.thenAccept(info -> {
            online.put(uuid, info);
            inFlight.remove(uuid);
        });
    }

    public CountryInfo getCached(UUID uuid) {
        return online.get(uuid);
    }

    public boolean hasOverride(UUID uuid) {
        return cache.getOverride(uuid) != null;
    }

    /** Manually sets a player's country (saved to disk, beats the IP lookup) and applies it right away. */
    public void setOverride(Player target, String code) {
        String upper = code.toUpperCase(java.util.Locale.ROOT);
        cache.setOverride(target.getUniqueId(), upper);
        CountryInfo info = CountryInfo.of(upper, FlagUtil.countryName(upper));
        online.put(target.getUniqueId(), info);
        applyStandalone(target, info);
    }

    /** Removes a manual country and goes back to the automatic IP lookup. */
    public void clearOverride(Player target, Runnable onDone) {
        cache.clearOverride(target.getUniqueId());
        forceRefresh(target, onDone);
    }

    /** Forces a fresh lookup regardless of cache/TTL — used by the admin command. */
    public void forceRefresh(Player player, Runnable onDone) {
        String manual = cache.getOverride(player.getUniqueId());
        if (manual != null) {
            // A manual country is never replaced by a lookup; use /nationalityflags clear first.
            CountryInfo info = CountryInfo.of(manual, FlagUtil.countryName(manual));
            online.put(player.getUniqueId(), info);
            applyStandalone(player, info);
            onDone.run();
            return;
        }
        InetAddress address = player.getAddress() != null ? player.getAddress().getAddress() : null;
        if (address == null) {
            onDone.run();
            return;
        }
        String fallbackCode = plugin.getConfig().getString("geoip.fallback-code", "UN");
        String fallbackName = plugin.getConfig().getString("geoip.fallback-name", "Unknown");
        geoService.get().lookup(address.getHostAddress(), ioExecutor, fallbackCode, fallbackName)
                .thenAccept(info -> {
                    cache.put(player.getUniqueId(), address.getHostAddress(), info);
                    online.put(player.getUniqueId(), info);
                    Bukkit.getScheduler().runTask(plugin, () -> {
                        applyStandalone(player, info);
                        onDone.run();
                    });
                });
    }

    private java.util.concurrent.CompletableFuture<CountryInfo> resolve(UUID uuid, InetAddress address) {
        String manual = cache.getOverride(uuid);
        if (manual != null) {
            return java.util.concurrent.CompletableFuture.completedFuture(
                    CountryInfo.of(manual, FlagUtil.countryName(manual)));
        }
        String fallbackCode = plugin.getConfig().getString("geoip.fallback-code", "UN");
        String fallbackName = plugin.getConfig().getString("geoip.fallback-name", "Unknown");

        if (address == null) {
            return java.util.concurrent.CompletableFuture.completedFuture(CountryInfo.fallback(fallbackCode, fallbackName));
        }

        boolean skipPrivate = plugin.getConfig().getBoolean("geoip.skip-private-ips", true);
        if (skipPrivate && !GeoLookupService.isPublicAddress(address)) {
            return java.util.concurrent.CompletableFuture.completedFuture(CountryInfo.fallback(fallbackCode, fallbackName));
        }

        String ip = address.getHostAddress();
        long ttlMillis = plugin.getConfig().getLong("geoip.cache-days", 14) * 24L * 60 * 60 * 1000;
        CountryInfo cached = cache.getFresh(uuid, ip, ttlMillis);
        if (cached != null) {
            return java.util.concurrent.CompletableFuture.completedFuture(cached);
        }

        return geoService.get().lookup(ip, ioExecutor, fallbackCode, fallbackName)
                .thenApply(info -> {
                    cache.put(uuid, ip, info);
                    return info;
                });
    }

    private void applyStandalone(Player player, CountryInfo info) {
        if (!plugin.getConfig().getBoolean("standalone.enabled", false)) {
            return;
        }
        String mode = plugin.getConfig().getString("display.mode", "TEXT");
        if ("NONE".equalsIgnoreCase(mode)) {
            return;
        }
        String tag = FlagUtil.render(plugin.getConfig(), info);
        Component tagComponent = LegacyComponentSerializer.legacyAmpersand().deserialize(tag);

        if (plugin.getConfig().getBoolean("standalone.apply-tablist", true)) {
            Component base = Component.text(player.getName());
            boolean prefixMode = "PREFIX".equalsIgnoreCase(plugin.getConfig().getString("standalone.position", "SUFFIX"));
            player.playerListName(prefixMode
                    ? tagComponent.append(Component.text(" ")).append(base)
                    : base.append(Component.text(" ")).append(tagComponent));
        }

        if (plugin.getConfig().getBoolean("standalone.apply-nametag", true)) {
            Scoreboard scoreboard = Bukkit.getScoreboardManager().getMainScoreboard();
            String teamName = "natflag_" + info.countryCode();
            Team team = scoreboard.getTeam(teamName);
            if (team == null) {
                team = scoreboard.registerNewTeam(teamName);
            }
            boolean prefixMode = "PREFIX".equalsIgnoreCase(plugin.getConfig().getString("standalone.position", "SUFFIX"));
            if (prefixMode) {
                team.prefix(tagComponent.append(Component.text(" ")));
            } else {
                team.suffix(Component.text(" ").append(tagComponent));
            }
            if (!team.hasEntry(player.getName())) {
                team.addEntry(player.getName());
            }
        }
    }
}
