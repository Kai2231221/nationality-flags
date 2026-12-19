package dev.flags.nationality.commands;

import dev.flags.nationality.CountryInfo;
import dev.flags.nationality.NationalityFlagsPlugin;
import dev.flags.nationality.PlayerConnectionListener;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

public final class NationalityCommand implements CommandExecutor, TabCompleter {

    private final NationalityFlagsPlugin plugin;
    private final PlayerConnectionListener listener;

    public NationalityCommand(NationalityFlagsPlugin plugin, PlayerConnectionListener listener) {
        this.plugin = plugin;
        this.listener = listener;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, String[] args) {
        if (args.length == 0) {
            sender.sendMessage(Component.text("Usage: /nationalityflags <reload|lookup <player>|refresh <player>>"));
            return true;
        }

        switch (args[0].toLowerCase()) {
            case "reload" -> {
                plugin.rebuildGeoService();
                sender.sendMessage(Component.text("NationalityFlags config reloaded."));
            }
            case "lookup" -> {
                if (args.length < 2) {
                    sender.sendMessage(Component.text("Usage: /nationalityflags lookup <player>"));
                    return true;
                }
                Player target = Bukkit.getPlayerExact(args[1]);
                if (target == null) {
                    sender.sendMessage(Component.text(args[1] + " is not online."));
                    return true;
                }
                CountryInfo info = listener.getCached(target.getUniqueId());
                if (info == null) {
                    sender.sendMessage(Component.text("No lookup result yet for " + target.getName() + "."));
                } else {
                    sender.sendMessage(Component.text(target.getName() + " -> " + info.countryName()
                            + " (" + info.countryCode() + ")" + (info.fallback() ? " [fallback]" : "")));
                }
            }
            case "refresh" -> {
                if (args.length < 2) {
                    sender.sendMessage(Component.text("Usage: /nationalityflags refresh <player>"));
                    return true;
                }
                Player target = Bukkit.getPlayerExact(args[1]);
                if (target == null) {
                    sender.sendMessage(Component.text(args[1] + " is not online."));
                    return true;
                }
                sender.sendMessage(Component.text("Refreshing " + target.getName() + "..."));
                listener.forceRefresh(target, () -> sender.sendMessage(Component.text("Done.")));
            }
            default -> sender.sendMessage(Component.text("Usage: /nationalityflags <reload|lookup <player>|refresh <player>>"));
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String alias, String[] args) {
        if (args.length == 1) {
            return List.of("reload", "lookup", "refresh").stream()
                    .filter(s -> s.startsWith(args[0].toLowerCase()))
                    .collect(Collectors.toList());
        }
        if (args.length == 2 && (args[0].equalsIgnoreCase("lookup") || args[0].equalsIgnoreCase("refresh"))) {
            String partial = args[1].toLowerCase();
            List<String> names = new ArrayList<>();
            for (Player p : Bukkit.getOnlinePlayers()) {
                if (p.getName().toLowerCase().startsWith(partial)) {
                    names.add(p.getName());
                }
            }
            return names;
        }
        return List.of();
    }
}
