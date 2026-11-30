package dev.orbital.strike;

import org.bukkit.Material;
import org.bukkit.configuration.file.FileConfiguration;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.logging.Logger;

/** Immutable-ish snapshot of config.yml. A new one is built on every reload. */
public final class Settings {

    public enum RetriggerMode { EXTEND, RESET, IGNORE }

    // attack
    int durationSeconds, maxDurationSeconds, maxConcurrentAttacks, offlineGraceSeconds, introTicks;
    RetriggerMode retrigger;
    boolean stopOnTargetDeath, protectDeathDrops;
    final Set<String> disabledWorlds = new HashSet<>();

    // timing
    int trackTicks, minTrackTicks, lockTicks, descentTicks, holdTicks, cooldownTicks;
    boolean rampUp;

    // tracking
    double predictionFactor, maxLeadBlocks, smoothing;

    // extra beams
    int extraBeams;
    double extraScatter, extraRadiusMultiplier;

    // crater
    double craterRadius, depthFactor, heightFactor, roughness;
    boolean breakLiquids, edgePhysics, clearEntities;
    boolean scorchEnabled;
    double scorchChance, scorchWidth;
    final List<Material> scorchBlocks = new ArrayList<>();
    boolean fireEnabled;
    double fireChance;

    // limits
    int maxBlocksPerStrike, maxBlocksPerSecond, maxMsPerTick, maxActiveStrikes;
    final Set<Material> protectedBlocks = EnumSet.noneOf(Material.class);

    // damage
    boolean damageEnabled, damagePlayers, damageMobs;
    double damageMax, damageMin, damageRadius, knockback;
    int igniteTicks;

    // visuals
    double beamHeight, beamRadius, beamStep, quality, soundVolume;
    boolean forceLongDistance, sounds;

    // messages
    String msgBroadcast, msgTitle, msgSubtitle, msgLockTitle, msgLockSubtitle,
            msgTracking, msgImpact, msgEndTitle, msgEndSubtitle;

    Settings(FileConfiguration c, Logger log) {
        durationSeconds = clampI(c.getInt("attack.duration-seconds", 60), 1, 3600);
        maxDurationSeconds = Math.max(durationSeconds, c.getInt("attack.max-duration-seconds", 300));
        maxConcurrentAttacks = clampI(c.getInt("attack.max-concurrent-attacks", 3), 1, 50);
        String mode = c.getString("attack.retrigger-mode", "EXTEND").toUpperCase(Locale.ROOT);
        RetriggerMode rm = RetriggerMode.EXTEND;
        try {
            rm = RetriggerMode.valueOf(mode);
        } catch (IllegalArgumentException ex) {
            log.warning("Unknown attack.retrigger-mode '" + mode + "', using EXTEND");
        }
        retrigger = rm;
        stopOnTargetDeath = c.getBoolean("attack.stop-on-target-death", true);
        offlineGraceSeconds = clampI(c.getInt("attack.offline-grace-seconds", 30), 0, 3600);
        introTicks = clampI(c.getInt("attack.intro-ticks", 40), 0, 600);
        protectDeathDrops = c.getBoolean("attack.protect-death-drops", true);
        for (String w : c.getStringList("attack.disabled-worlds")) {
            disabledWorlds.add(w.toLowerCase(Locale.ROOT));
        }

        trackTicks = clampI(c.getInt("timing.track-ticks", 50), 1, 1200);
        minTrackTicks = clampI(c.getInt("timing.min-track-ticks", 18), 1, 1200);
        rampUp = c.getBoolean("timing.ramp-up", true);
        lockTicks = clampI(c.getInt("timing.lock-ticks", 28), 2, 400);
        descentTicks = clampI(c.getInt("timing.descent-ticks", 6), 1, 100);
        holdTicks = clampI(c.getInt("timing.hold-ticks", 16), 1, 200);
        cooldownTicks = clampI(c.getInt("timing.cooldown-ticks", 8), 0, 400);

        predictionFactor = clampD(c.getDouble("tracking.prediction-factor", 0.9), 0, 2);
        maxLeadBlocks = clampD(c.getDouble("tracking.max-lead-blocks", 22), 0, 128);
        smoothing = clampD(c.getDouble("tracking.smoothing", 0.35), 0.01, 1);

        extraBeams = clampI(c.getInt("extra-beams.count", 2), 0, 12);
        extraScatter = clampD(c.getDouble("extra-beams.scatter-radius", 22), 1, 128);
        extraRadiusMultiplier = clampD(c.getDouble("extra-beams.radius-multiplier", 0.6), 0.1, 2);

        craterRadius = clampD(c.getDouble("crater.radius", 12), 1, 48);
        depthFactor = clampD(c.getDouble("crater.depth-factor", 0.85), 0.1, 3);
        heightFactor = clampD(c.getDouble("crater.height-factor", 1.0), 0.1, 3);
        roughness = clampD(c.getDouble("crater.roughness", 0.3), 0, 1);
        breakLiquids = c.getBoolean("crater.destroy-liquids", true);
        edgePhysics = c.getBoolean("crater.edge-physics", true);
        clearEntities = c.getBoolean("crater.clear-entities", true);
        scorchEnabled = c.getBoolean("crater.scorch.enabled", true);
        scorchChance = clampD(c.getDouble("crater.scorch.chance", 0.55), 0, 1);
        scorchWidth = clampD(c.getDouble("crater.scorch.width", 1.6), 0.5, 6);
        for (String n : c.getStringList("crater.scorch.blocks")) {
            Material m = Material.matchMaterial(n);
            if (m == null || !m.isBlock()) log.warning("Unknown scorch block: " + n);
            else scorchBlocks.add(m);
        }
        if (scorchBlocks.isEmpty()) scorchBlocks.add(Material.BLACKSTONE);
        fireEnabled = c.getBoolean("fire.enabled", true);
        fireChance = clampD(c.getDouble("fire.chance", 0.10), 0, 1);

        maxBlocksPerStrike = clampI(c.getInt("limits.max-blocks-per-strike", 7000), 1, 500_000);
        maxBlocksPerSecond = clampI(c.getInt("limits.max-blocks-per-second", 15000), 20, 1_000_000);
        maxMsPerTick = clampI(c.getInt("limits.max-ms-per-tick", 10), 1, 45);
        maxActiveStrikes = clampI(c.getInt("limits.max-active-strikes", 12), 1, 200);
        for (String n : c.getStringList("protected-blocks")) {
            Material m = Material.matchMaterial(n);
            if (m == null) log.warning("Unknown protected block: " + n);
            else protectedBlocks.add(m);
        }

        damageEnabled = c.getBoolean("damage.enabled", true);
        damageMax = Math.max(0, c.getDouble("damage.max", 60));
        damageMin = Math.max(0, c.getDouble("damage.min", 6));
        damageRadius = clampD(c.getDouble("damage.radius", 14), 1, 96);
        damagePlayers = c.getBoolean("damage.players", true);
        damageMobs = c.getBoolean("damage.mobs", true);
        knockback = clampD(c.getDouble("damage.knockback", 1.6), 0, 10);
        igniteTicks = clampI(c.getInt("damage.ignite-ticks", 100), 0, 2000);

        beamHeight = clampD(c.getDouble("visuals.beam-height", 300), 20, 1500);
        beamRadius = clampD(c.getDouble("visuals.beam-radius", 1.4), 0.2, 8);
        beamStep = clampD(c.getDouble("visuals.beam-step", 4.0), 0.5, 16);
        quality = clampD(c.getDouble("visuals.quality", 1.0), 0.1, 3);
        forceLongDistance = c.getBoolean("visuals.force-long-distance", true);
        sounds = c.getBoolean("visuals.sounds", true);
        soundVolume = clampD(c.getDouble("visuals.sound-volume", 6.0), 0.1, 30);

        msgBroadcast = c.getString("messages.broadcast", "");
        msgTitle = c.getString("messages.title", "");
        msgSubtitle = c.getString("messages.subtitle", "");
        msgLockTitle = c.getString("messages.lock-title", "");
        msgLockSubtitle = c.getString("messages.lock-subtitle", "");
        msgTracking = c.getString("messages.actionbar-tracking", "");
        msgImpact = c.getString("messages.actionbar-impact", "");
        msgEndTitle = c.getString("messages.end-title", "");
        msgEndSubtitle = c.getString("messages.end-subtitle", "");
    }

    boolean isProtected(Material m) {
        return protectedBlocks.contains(m);
    }

    private static int clampI(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    private static double clampD(double v, double lo, double hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
