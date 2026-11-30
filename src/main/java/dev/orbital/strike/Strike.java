package dev.orbital.strike;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import java.util.Locale;
import java.util.UUID;

/** One laser beam: warning/charge -> descent -> impact -> lingering beam. */
final class Strike {
    private final OrbitalStrikePlugin plugin;
    private final World world;
    private final double x, z;
    private final int impactY;
    private final double radius;
    private final boolean main;
    private final int fireDelay;
    private final UUID targetId;
    private final double topY;
    private int age = 0;

    Strike(OrbitalStrikePlugin plugin, World world, double x, double z, int impactY,
           double radius, boolean main, int fireDelay, UUID targetId) {
        this.plugin = plugin;
        this.world = world;
        this.x = x;
        this.z = z;
        this.impactY = impactY;
        this.radius = radius;
        this.main = main;
        this.fireDelay = Math.max(2, fireDelay);
        this.targetId = targetId;
        this.topY = impactY + plugin.settings().beamHeight;
    }

    UUID targetId() {
        return targetId;
    }

    /** @return true when finished */
    boolean tick() {
        Settings s = plugin.settings();
        int a = age++;
        int impactAge = fireDelay + s.descentTicks;
        if (a < fireDelay) {
            charge(s, a);
        } else if (a < impactAge) {
            descend(s, a);
        } else {
            if (a == impactAge) impact(s);
            hold(s, a - impactAge);
        }
        return a >= impactAge + s.holdTicks;
    }

    private void sound(Sound snd, double vol, float pitch) {
        Settings s = plugin.settings();
        if (!s.sounds) return;
        world.playSound(new Location(world, x, impactY + 1, z), snd, SoundCategory.MASTER,
                (float) (s.soundVolume * vol), pitch);
    }

    private void charge(Settings s, int a) {
        double p = (double) a / (fireDelay - 1);
        double groundY = impactY + 1.2;
        int[] rgb = Fx.heat(p);

        if (a == 0 && main) sound(Sound.BLOCK_BEACON_ACTIVATE, 0.8, 0.6f);

        if (a % 2 == 0) {
            Fx.ring(world, x, groundY, z, radius, (int) (radius * 5), Fx.dust(Fx.RED, 1.6f));
            Fx.ring(world, x, groundY, z, Math.max(1.0, radius * (1.0 - p)), (int) (radius * 3),
                    Fx.dust(new int[]{255, 150, 30}, 1.3f));
            Fx.beam(world, x, z, impactY + 1, topY, 0.2 + 0.8 * p, rgb, (float) (1.0 + p * 1.5), false, 1.0);
            Fx.orb(world, x, topY, z, p, rgb);
        }

        if (main) {
            int interval = (int) Math.max(2, Math.round(10 - 8 * p));
            if (a % interval == 0) sound(Sound.BLOCK_NOTE_BLOCK_PLING, 0.6, (float) (0.7 + 1.2 * p));

            if (a % 4 == 0 && !s.msgImpact.isEmpty()) {
                Player t = Bukkit.getPlayer(targetId);
                if (t != null) {
                    double secs = (fireDelay + s.descentTicks - a) / 20.0;
                    Fx.actionbar(t, s.msgImpact.replace("%time%", String.format(Locale.ROOT, "%.1f", secs)));
                }
            }
        }
    }

    private void descend(Settings s, int a) {
        if (a == fireDelay) {
            if (main) {
                sound(Sound.ENTITY_WARDEN_SONIC_BOOM, 1.0, 0.7f);
                sound(Sound.BLOCK_BEACON_POWER_SELECT, 0.8, 0.5f);
            } else {
                sound(Sound.ENTITY_FIREWORK_ROCKET_BLAST, 0.6, 0.6f);
            }
        }
        double t = (a - fireDelay + 1) / (double) Math.max(1, s.descentTicks);
        double bottom = impactY + 1;
        double head = topY - (topY - bottom) * t;
        double rad = s.beamRadius * (main ? 1.0 : 0.6);
        Fx.beam(world, x, z, head, topY, rad, Fx.FIRE_BEAM, 3.0f, true, main ? 1.0 : 1.8);
        Fx.p(world, org.bukkit.Particle.FIREWORKS_SPARK, x, head, z, Fx.n(12), rad, 1, rad, 0.3, null);
    }

    private void impact(Settings s) {
        double cy = impactY + 1;
        Fx.impact(world, x, cy, z, radius, main);
        sound(Sound.ENTITY_GENERIC_EXPLODE, main ? 1.0 : 0.7, 0.6f);
        sound(Sound.ENTITY_LIGHTNING_BOLT_THUNDER, 1.0, 0.8f);
        sound(Sound.ENTITY_DRAGON_FIREBALL_EXPLODE, 0.8, 0.5f);

        // Crater first (it clears frames / dropped items), damage afterwards so death drops survive.
        DestructionManager.Job job = CraterBuilder.build(plugin, world, x, impactY, z, radius);
        plugin.destruction().submit(job);
        damage(s);
    }

    private void damage(Settings s) {
        if (!s.damageEnabled) return;
        double r = s.damageRadius * (main ? 1.0 : s.extraRadiusMultiplier);
        Location c = new Location(world, x, impactY + 0.5, z);
        for (Entity e : world.getNearbyEntities(c, r, r, r)) {
            if (!(e instanceof LivingEntity le) || e instanceof ArmorStand) continue;
            if (le instanceof Player) {
                if (!s.damagePlayers) continue;
            } else if (!s.damageMobs) continue;

            Location el = le.getLocation();
            double dist = el.distance(c);
            if (dist > r) continue;
            double f = 1.0 - dist / r;
            double dmg = s.damageMin + (s.damageMax - s.damageMin) * f;

            Vector dir = el.toVector().subtract(c.toVector());
            if (dir.lengthSquared() < 0.01) dir = new Vector(0, 1, 0);
            dir.normalize().multiply(s.knockback * f).setY(0.4 + 0.8 * f);

            if (s.igniteTicks > 0) le.setFireTicks(s.igniteTicks);
            le.setVelocity(dir);
            le.damage(dmg);
        }
    }

    private void hold(Settings s, int h) {
        double f = (double) h / Math.max(1, s.holdTicks);
        double rad = s.beamRadius * (main ? 1.0 : 0.6) * (1.15 - 0.85 * f);
        Fx.beam(world, x, z, impactY + 1, topY, rad, Fx.FIRE_BEAM, (float) (3.0 - 1.5 * f), true, main ? 1.0 : 1.8);
        Fx.lingering(world, x, impactY + 1, z, radius);
        if (h % 2 == 0 && f < 0.8) {
            Fx.shock(world, x, impactY + 1.5, z, radius * (0.3 + 1.6 * f), (int) (radius * 3.5));
        }
    }
}
