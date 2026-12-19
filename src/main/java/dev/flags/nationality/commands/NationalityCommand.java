package dev.flags.nationality.commands;

import dev.flags.nationality.CountryInfo;
import dev.flags.nationality.FlagUtil;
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
            sender.sendMessage(Component.text("Usage: /nationalityflags <reload|lookup <player>|refresh <player>|set <player> <code>|clear <player>>"));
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
                            + " (" + info.countryCode() + ")" + (info.fallback() ? " [fallback]" : "")
                            + (listener.hasOverride(target.getUniqueId()) ? " [manual]" : "")));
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
            case "set" -> {
                Player target;
                String codeArg;
                if (args.length >= 3) {
                    target = Bukkit.getPlayerExact(args[1]);
                    codeArg = args[2];
                    if (target == null) {
                        sender.sendMessage(Component.text(args[1] + " is not online."));
                        return true;
                    }
                } else if (args.length == 2 && sender instanceof Player self) {
                    target = self;
                    codeArg = args[1];
                } else {
                    sender.sendMessage(Component.text("Usage: /nationalityflags set <player> <code>  (example: /nationalityflags set Steve ID)"));
                    return true;
                }
                String code = codeArg.toUpperCase(java.util.Locale.ROOT);
                if (!code.matches("[A-Z]{2}")) {
                    sender.sendMessage(Component.text("Use a 2-letter country code like ID, US, GB, DE."));
                    return true;
                }
                listener.setOverride(target, code);
                sender.sendMessage(Component.text(target.getName() + " is now set to " + FlagUtil.countryName(code)
                        + " (" + code + "). Undo with /nationalityflags clear " + target.getName()));
            }
            case "clear" -> {
                Player target;
                if (args.length >= 2) {
                    target = Bukkit.getPlayerExact(args[1]);
                    if (target == null) {
                        sender.sendMessage(Component.text(args[1] + " is not online."));
                        return true;
                    }
                } else if (sender instanceof Player self) {
                    target = self;
                } else {
                    sender.sendMessage(Component.text("Usage: /nationalityflags clear <player>"));
                    return true;
                }
                final Player t = target;
                sender.sendMessage(Component.text("Cleared manual country for " + t.getName() + ", looking up again..."));
                listener.clearOverride(t, () -> sender.sendMessage(Component.text("Done.")));
            }
            default -> sender.sendMessage(Component.text("Usage: /nationalityflags <reload|lookup <player>|refresh <player>|set <player> <code>|clear <player>>"));
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String alias, String[] args) {
        if (args.length == 1) {
            return List.of("reload", "lookup", "refresh", "set", "clear").stream()
                    .filter(s -> s.startsWith(args[0].toLowerCase()))
                    .collect(Collectors.toList());
        }
        if (args.length == 2 && (args[0].equalsIgnoreCase("lookup") || args[0].equalsIgnoreCase("refresh")
                || args[0].equalsIgnoreCase("set") || args[0].equalsIgnoreCase("clear"))) {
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
