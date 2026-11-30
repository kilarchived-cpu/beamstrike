package dev.orbital.strike;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/** Owns all active attacks and beams and drives them from a single 1-tick timer. */
final class AttackManager {

    record StartResult(boolean ok, String message) {}

    private final OrbitalStrikePlugin plugin;
    private final Map<UUID, Attack> attacks = new LinkedHashMap<>();
    private final List<Strike> strikes = new ArrayList<>();
    private BukkitTask task;

    AttackManager(OrbitalStrikePlugin plugin) {
        this.plugin = plugin;
    }

    void startTicking() {
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
    }

    void shutdown() {
        if (task != null) task.cancel();
        stopAll();
    }

    StartResult start(Player target, Integer seconds, boolean once) {
        Settings s = plugin.settings();
        String world = target.getWorld().getName().toLowerCase(Locale.ROOT);
        if (s.disabledWorlds.contains(world)) {
            return new StartResult(false, "Orbital strikes are disabled in world '" + world + "'.");
        }
        int secs = seconds == null ? s.durationSeconds : Math.max(1, Math.min(seconds, s.maxDurationSeconds));

        Attack existing = attacks.get(target.getUniqueId());
        if (existing != null) {
            if (once) return new StartResult(false, target.getName() + " is already under attack.");
            switch (s.retrigger) {
                case IGNORE:
                    return new StartResult(false, target.getName() + " is already under attack (ignored).");
                case RESET:
                    existing.reset(secs);
                    return new StartResult(true, "Attack on " + target.getName() + " reset to " + secs + "s.");
                default:
                    existing.extend(secs, s.maxDurationSeconds);
                    return new StartResult(true, "Attack on " + target.getName() + " extended (now "
                            + existing.remainingSeconds() + "s left).");
            }
        }
        if (attacks.size() >= s.maxConcurrentAttacks) {
            return new StartResult(false, "Max concurrent attacks reached (" + s.maxConcurrentAttacks + ").");
        }
        Attack a = new Attack(plugin, target, once ? Math.max(secs, 5) : secs, once ? 1 : -1);
        attacks.put(target.getUniqueId(), a);
        a.begin();
        return new StartResult(true, (once ? "Single strike" : "Orbital bombardment (" + secs + "s)")
                + " started on " + target.getName() + ".");
    }

    boolean addStrike(Strike strike) {
        if (strikes.size() >= plugin.settings().maxActiveStrikes) return false;
        strikes.add(strike);
        return true;
    }

    /** Stops one player's attack (or all when id is null). Beams not yet landed are cancelled too. */
    int stop(UUID id) {
        int n = 0;
        if (id == null) {
            n = attacks.size();
            for (Attack a : attacks.values()) {
                a.endReason = "stopped by command";
                a.finished();
            }
            attacks.clear();
            strikes.clear();
            plugin.destruction().clear();
        } else {
            Attack a = attacks.remove(id);
            if (a != null) {
                n = 1;
                a.endReason = "stopped by command";
                a.finished();
                strikes.removeIf(st -> st.targetId().equals(id));
            }
        }
        return n;
    }

    int stopAll() {
        return stop(null);
    }

    UUID findTarget(String name) {
        for (Attack a : attacks.values()) {
            if (a.targetName.equalsIgnoreCase(name)) return a.targetId;
        }
        return null;
    }

    List<String> statusLines() {
        Settings s = plugin.settings();
        List<String> out = new ArrayList<>();
        out.add("Active attacks: " + attacks.size() + "/" + s.maxConcurrentAttacks
                + " | beams in flight: " + strikes.size() + "/" + s.maxActiveStrikes);
        out.add("Blocks queued: " + plugin.destruction().pendingBlocks()
                + " | blocks changed since start: " + plugin.destruction().totalChanged());
        for (Attack a : attacks.values()) {
            out.add(" - " + a.targetName + ": " + a.remainingSeconds() + "s left, " + a.strikesFired + " strikes fired");
        }
        return out;
    }

    List<String> activeTargetNames() {
        List<String> names = new ArrayList<>();
        for (Attack a : attacks.values()) names.add(a.targetName);
        return names;
    }

    boolean isTargeted(UUID id) {
        return attacks.containsKey(id);
    }

    private void tick() {
        Settings s = plugin.settings();

        Iterator<Attack> ai = attacks.values().iterator();
        while (ai.hasNext()) {
            Attack a = ai.next();
            try {
                if (a.tick()) {
                    ai.remove();
                    a.finished();
                    plugin.getLogger().info("Attack on " + a.targetName + " ended (" + a.endReason
                            + ") after " + a.strikesFired + " strikes.");
                }
            } catch (Throwable t) {
                plugin.getLogger().warning("Attack on " + a.targetName + " crashed and was removed: " + t);
                t.printStackTrace();
                ai.remove();
            }
        }

        Iterator<Strike> si = strikes.iterator();
        while (si.hasNext()) {
            Strike st = si.next();
            try {
                if (st.tick()) si.remove();
            } catch (Throwable t) {
                plugin.getLogger().warning("Strike failed and was removed: " + t);
                t.printStackTrace();
                si.remove();
            }
        }

        try {
            plugin.destruction().tick(s);
        } catch (Throwable t) {
            plugin.getLogger().warning("Destruction queue error: " + t);
            t.printStackTrace();
            plugin.destruction().clear();
        }
    }
}
