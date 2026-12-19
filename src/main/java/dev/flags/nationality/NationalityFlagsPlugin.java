package dev.flags.nationality;

import dev.flags.nationality.commands.NationalityCommand;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

public final class NationalityFlagsPlugin extends JavaPlugin {

    private final AtomicReference<GeoLookupService> geoService = new AtomicReference<>();
    private CountryCache cache;
    private ExecutorService ioExecutor;
    private PlayerConnectionListener listener;

    @Override
    public void onEnable() {
        saveDefaultConfig();

        cache = new CountryCache(getDataFolder(), getLogger());
        cache.load();

        ioExecutor = Executors.newFixedThreadPool(2, r -> {
            Thread t = new Thread(r, "NationalityFlags-IO");
            t.setDaemon(true);
            return t;
        });

        rebuildGeoService();

        listener = new PlayerConnectionListener(this, cache, geoService, ioExecutor);
        getServer().getPluginManager().registerEvents(listener, this);

        NationalityCommand command = new NationalityCommand(this, listener);
        var pluginCommand = getCommand("nationalityflags");
        if (pluginCommand != null) {
            pluginCommand.setExecutor(command);
            pluginCommand.setTabCompleter(command);
        }

        if (getServer().getPluginManager().isPluginEnabled("PlaceholderAPI")) {
            try {
                new dev.flags.nationality.NationalityPlaceholderExpansion(this, listener).register();
                getLogger().info("Hooked into PlaceholderAPI. Use %nationalityflag_flag%, %nationalityflag_code%, %nationalityflag_country%.");
            } catch (Throwable t) {
                getLogger().warning("PlaceholderAPI was detected but the expansion failed to register: " + t.getMessage());
            }
        } else {
            getLogger().info("PlaceholderAPI not found. Either install it and use %nationalityflag_flag% in your "
                    + "tab/nametag plugin, or enable 'standalone.enabled' in config.yml.");
        }

        // Periodically flush the cache to disk instead of only on disable, in case of a crash.
        getServer().getScheduler().runTaskTimerAsynchronously(this, cache::saveAsync, 20L * 60, 20L * 60 * 5);
    }

    @Override
    public void onDisable() {
        if (cache != null) {
            cache.saveAsync();
        }
        if (ioExecutor != null) {
            ioExecutor.shutdown();
            try {
                if (!ioExecutor.awaitTermination(3, TimeUnit.SECONDS)) {
                    ioExecutor.shutdownNow();
                }
            } catch (InterruptedException e) {
                ioExecutor.shutdownNow();
                Thread.currentThread().interrupt();
            }
        }
    }

    public void rebuildGeoService() {
        reloadConfig();
        String url = getConfig().getString("geoip.provider-url", "http://ip-api.com/json/%ip%?fields=status,countryCode,country,query");
        int timeoutMs = getConfig().getInt("geoip.timeout-ms", 4000);
        boolean debug = getConfig().getBoolean("debug", false);
        geoService.set(new GeoLookupService(url, timeoutMs, getLogger(), debug));
    }

    public PlayerConnectionListener getListener() {
        return listener;
    }
}
