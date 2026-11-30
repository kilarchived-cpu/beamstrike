package dev.orbital.strike;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

public final class OrbitalCommand implements TabExecutor {
    private static final List<String> SUBS = List.of("start", "once", "stop", "status", "reload", "help");

    private final OrbitalStrikePlugin plugin;

    OrbitalCommand(OrbitalStrikePlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("orbitalstrike.use")) {
            sender.sendMessage("§cYou do not have permission to use this.");
            return true;
        }
        if (args.length == 0) {
            if (sender instanceof Player) return start(sender, args, 0, false);
            usage(sender);
            return true;
        }
        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "start":
                return start(sender, args, 1, false);
            case "once":
            case "strike":
                return start(sender, args, 1, true);
            case "stop":
                return stop(sender, args);
            case "status":
                for (String line : plugin.attacks().statusLines()) sender.sendMessage("§e" + line);
                return true;
            case "reload":
                plugin.reloadSettings();
                sender.sendMessage("§aOrbitalStrike configuration reloaded.");
                return true;
            case "help":
                usage(sender);
                return true;
            default:
                return start(sender, args, 0, false);   // /orbitalstrike <player> [seconds]
        }
    }

    private void usage(CommandSender sender) {
        sender.sendMessage("§6/orbitalstrike <player> [seconds] §7- start a bombardment (same as start)");
        sender.sendMessage("§6/orbitalstrike start <player> [seconds]");
        sender.sendMessage("§6/orbitalstrike once <player> §7- a single homing strike");
        sender.sendMessage("§6/orbitalstrike stop [player] §7- stop immediately");
        sender.sendMessage("§6/orbitalstrike status §7| §6reload");
    }

    private boolean start(CommandSender sender, String[] args, int idx, boolean once) {
        String name = args.length > idx ? args[idx] : null;
        Integer secs = null;
        if (args.length > idx + 1) {
            try {
                secs = Integer.parseInt(args[idx + 1]);
            } catch (NumberFormatException ex) {
                sender.sendMessage("§cDuration must be a whole number of seconds.");
                return true;
            }
        }
        List<Player> targets = resolve(sender, name);
        if (targets.isEmpty()) {
            sender.sendMessage(name == null
                    ? "§cSpecify a player: /orbitalstrike start <player> [seconds]"
                    : "§cPlayer '" + name + "' is not online.");
            return true;
        }
        for (Player t : targets) {
            AttackManager.StartResult r = plugin.attacks().start(t, secs, once);
            sender.sendMessage((r.ok() ? "§a" : "§c") + r.message());
        }
        return true;
    }

    private boolean stop(CommandSender sender, String[] args) {
        if (args.length < 2) {
            int n = plugin.attacks().stopAll();
            sender.sendMessage("§aStopped " + n + " attack(s) and cleared all queued strikes.");
            return true;
        }
        UUID id = plugin.attacks().findTarget(args[1]);
        if (id == null) {
            sender.sendMessage("§c" + args[1] + " is not under attack.");
            return true;
        }
        plugin.attacks().stop(id);
        sender.sendMessage("§aAttack on " + args[1] + " stopped.");
        return true;
    }

    private List<Player> resolve(CommandSender sender, String name) {
        List<Player> out = new ArrayList<>();
        if (name == null) {
            if (sender instanceof Player p) out.add(p);
            return out;
        }
        if (name.startsWith("@")) {
            try {
                for (Entity e : Bukkit.selectEntities(sender, name)) {
                    if (e instanceof Player p) out.add(p);
                }
            } catch (IllegalArgumentException ignored) {
                // bad selector
            }
            return out;
        }
        Player p = Bukkit.getPlayerExact(name);
        if (p == null) p = Bukkit.getPlayer(name);
        if (p != null) out.add(p);
        return out;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> out = new ArrayList<>();
        if (!sender.hasPermission("orbitalstrike.use")) return out;
        if (args.length == 1) {
            addMatches(out, SUBS, args[0]);
            addMatches(out, onlineNames(), args[0]);
        } else if (args.length == 2) {
            String sub = args[0].toLowerCase(Locale.ROOT);
            if (sub.equals("start") || sub.equals("once")) addMatches(out, onlineNames(), args[1]);
            else if (sub.equals("stop")) addMatches(out, plugin.attacks().activeTargetNames(), args[1]);
            else if (!SUBS.contains(sub)) out.add("60");
        } else if (args.length == 3) {
            out.add("60");
        }
        return out;
    }

    private List<String> onlineNames() {
        List<String> names = new ArrayList<>();
        for (Player p : Bukkit.getOnlinePlayers()) names.add(p.getName());
        return names;
    }

    private void addMatches(List<String> out, List<String> options, String prefix) {
        String lower = prefix.toLowerCase(Locale.ROOT);
        for (String o : options) {
            if (o.toLowerCase(Locale.ROOT).startsWith(lower)) out.add(o);
        }
    }
}
