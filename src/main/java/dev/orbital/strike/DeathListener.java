package dev.orbital.strike;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;

/** Makes a killed target's dropped items fire/explosion proof so the streamer's gear is not burned. */
final class DeathListener implements Listener {
    private final OrbitalStrikePlugin plugin;

    DeathListener(OrbitalStrikePlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent e) {
        if (!plugin.settings().protectDeathDrops) return;
        if (e.getKeepInventory()) return;
        if (!plugin.attacks().isTargeted(e.getEntity().getUniqueId())) return;
        Location loc = e.getEntity().getLocation();
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (loc.getWorld() == null) return;
            for (Entity en : loc.getWorld().getNearbyEntities(loc, 6, 6, 6)) {
                if (en instanceof Item it) it.setInvulnerable(true);
            }
        });
    }
}
