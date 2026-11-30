package dev.orbital.strike;

import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;

import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * One bombardment against one player. Tracks the player every tick (with velocity prediction),
 * repeatedly spawns Strikes at the predicted position, and ends when time runs out.
 */
final class Attack {
    private enum Phase { TRACK, WAIT }

    private final OrbitalStrikePlugin plugin;
    final UUID targetId;
    final String targetName;

    private int remainingTicks;
    private int elapsedTicks = 0;
    private int cyclesLeft;               // -1 = unlimited
    private Phase phase = Phase.TRACK;
    private int phaseTick = 0;
    private int phaseLength;
    private boolean firstCycle = true;
    private int offlineTicks = 0;
    int strikesFired = 0;
    String endReason = "duration elapsed";

    private World lastWorld;
    private double lx, ly, lz;            // last seen position
    private double vx, vy, vz;            // smoothed velocity (blocks / tick)
    private double ax, ay, az;            // current aim point

    Attack(OrbitalStrikePlugin plugin, Player target, int seconds, int cycles) {
        this.plugin = plugin;
        this.targetId = target.getUniqueId();
        this.targetName = target.getName();
        this.remainingTicks = seconds * 20;
        this.cyclesLeft = cycles;
        this.phaseLength = trackLength(plugin.settings());
    }

    int remainingSeconds() {
        return Math.max(0, remainingTicks / 20);
    }

    void extend(int seconds, int maxSeconds) {
        remainingTicks = Math.min(remainingTicks + seconds * 20, maxSeconds * 20);
    }

    void reset(int seconds) {
        remainingTicks = seconds * 20;
    }

    void begin() {
        Settings s = plugin.settings();
        Player p = Bukkit.getPlayer(targetId);
        if (p != null) {
            Fx.title(p, s.msgTitle, s.msgSubtitle, 5, 50, 15);
            if (s.sounds) {
                p.playSound(p.getLocation(), Sound.ENTITY_ENDER_DRAGON_GROWL, SoundCategory.MASTER, 0.8f, 0.5f);
            }
        }
        if (!s.msgBroadcast.isEmpty()) {
            Bukkit.broadcast(Fx.legacy(s.msgBroadcast.replace("%player%", targetName)));
        }
    }

    void finished() {
        Settings s = plugin.settings();
        Player p = Bukkit.getPlayer(targetId);
        if (p != null && !p.isDead() && !endReason.equals("stopped by command") ) {
            Fx.title(p, s.msgEndTitle, s.msgEndSubtitle, 5, 50, 20);
        }
    }

    /** @return true when this attack is over */
    boolean tick() {
        Settings s = plugin.settings();
        elapsedTicks++;
        remainingTicks--;

        Player p = Bukkit.getPlayer(targetId);
        if (p == null) {
            if (++offlineTicks > s.offlineGraceSeconds * 20) {
                endReason = "target left the server";
                return true;
            }
            return remainingTicks <= 0 && phase == Phase.TRACK;
        }
        offlineTicks = 0;
        if (p.isDead()) {
            if (s.stopOnTargetDeath) {
                endReason = "target was killed";
                return true;
            }
            return remainingTicks <= 0 && phase == Phase.TRACK;   // paused while dead
        }

        updateMotion(p);

        if (phase == Phase.TRACK) {
            if (remainingTicks <= 0) {
                endReason = "duration elapsed";
                return true;
            }
            phaseTick++;
            double[] d = desired(p, s);
            ax += (d[0] - ax) * s.smoothing;
            ay += (d[1] - ay) * s.smoothing;
            az += (d[2] - az) * s.smoothing;

            if (phaseTick % 2 == 0) drawMarker(s);
            if (phaseTick % 20 == 1) {
                Fx.actionbar(p, s.msgTracking);
                if (s.sounds) {
                    p.playSound(p.getLocation(), Sound.BLOCK_BEACON_AMBIENT, SoundCategory.MASTER, 0.7f, 1.6f);
                }
            }
            if (phaseTick >= phaseLength) {
                lockOn(p, s);
                phase = Phase.WAIT;
                phaseTick = 0;
                phaseLength = s.lockTicks + s.descentTicks + s.cooldownTicks;
            }
        } else {
            phaseTick++;
            if (phaseTick >= phaseLength) {
                if (cyclesLeft == 0) {
                    endReason = "strike delivered";
                    return true;
                }
                if (remainingTicks <= 0) {
                    endReason = "duration elapsed";
                    return true;
                }
                phase = Phase.TRACK;
                phaseTick = 0;
                firstCycle = false;
                phaseLength = trackLength(s);
            }
        }
        return false;
    }

    private int trackLength(Settings s) {
        double total = elapsedTicks + Math.max(remainingTicks, 1);
        double prog = s.rampUp ? Math.min(1.0, elapsedTicks / total) : 0.0;
        int len = (int) Math.round(s.trackTicks + (s.minTrackTicks - s.trackTicks) * prog);
        len = Math.max(len, 5);
        if (firstCycle) len += s.introTicks;
        return len;
    }

    private void updateMotion(Player p) {
        org.bukkit.Location l = p.getLocation();
        World w = l.getWorld();
        double x = l.getX(), y = l.getY(), z = l.getZ();
        if (lastWorld != w) {
            vx = vy = vz = 0;
            ax = x; ay = y; az = z;
        } else {
            double dx = x - lx, dy = y - ly, dz = z - lz;
            if (dx * dx + dy * dy + dz * dz > 144) {          // teleport / pearl / respawn
                vx = vy = vz = 0;
                ax = x; ay = y; az = z;
            } else {
                vx = vx * 0.6 + dx * 0.4;
                vy = vy * 0.6 + dy * 0.4;
                vz = vz * 0.6 + dz * 0.4;
            }
        }
        lastWorld = w;
        lx = x; ly = y; lz = z;
    }

    /** Where the player will be when a beam fired now would land. */
    private double[] desired(Player p, Settings s) {
        double lead = (s.lockTicks + s.descentTicks) * s.predictionFactor;
        double hx = vx * lead, hz = vz * lead;
        double hl = Math.sqrt(hx * hx + hz * hz);
        if (hl > s.maxLeadBlocks && hl > 0) {
            double k = s.maxLeadBlocks / hl;
            hx *= k;
            hz *= k;
        }
        double hy = Math.max(-12, Math.min(4, vy * lead));
        return new double[]{lx + hx, ly + hy, lz + hz};
    }

    private void drawMarker(Settings s) {
        World w = lastWorld;
        if (w == null) return;
        int iy = resolveImpactY(w, ax, ay, az);
        Fx.beam(w, ax, az, iy + 1, iy + s.beamHeight, 0.3, Fx.RED, 1.0f, false, 1.0);
        Fx.ring(w, ax, iy + 1.2, az, 1.5, 14, Fx.dust(Fx.RED, 1.2f));
        Fx.ring(w, ax, iy + 1.2, az, 3.0, 20, Fx.dust(Fx.RED, 1.0f));
    }

    private void lockOn(Player p, Settings s) {
        double[] d = desired(p, s);
        ax = d[0]; ay = d[1]; az = d[2];
        World w = lastWorld;
        if (w == null) return;

        AttackManager mgr = plugin.attacks();
        int iy = resolveImpactY(w, ax, ay, az);
        if (mgr.addStrike(new Strike(plugin, w, ax, az, iy, s.craterRadius, true, s.lockTicks, targetId))) {
            strikesFired++;
        }

        ThreadLocalRandom r = ThreadLocalRandom.current();
        for (int i = 0; i < s.extraBeams; i++) {
            double ang = r.nextDouble() * Math.PI * 2;
            double dist = s.extraScatter * (0.35 + 0.65 * r.nextDouble());
            double ex = ax + Math.cos(ang) * dist;
            double ez = az + Math.sin(ang) * dist;
            int ey = resolveImpactY(w, ex, ay, ez);
            mgr.addStrike(new Strike(plugin, w, ex, ez, ey, s.craterRadius * s.extraRadiusMultiplier,
                    false, s.lockTicks + 6 + i * 5 + r.nextInt(4), targetId));
        }

        if (cyclesLeft > 0) cyclesLeft--;
        Fx.title(p, s.msgLockTitle, s.msgLockSubtitle, 0, 25, 5);
        if (s.sounds) {
            p.playSound(p.getLocation(), Sound.BLOCK_RESPAWN_ANCHOR_CHARGE, SoundCategory.MASTER, 1.0f, 0.5f);
        }
    }

    /**
     * Finds the block the beam should hit: the first solid/liquid block at or below the aim point.
     * If the player is underground the strike lands at their level (so digging down does not save them).
     */
    static int resolveImpactY(World w, double x, double y, double z) {
        int bx = (int) Math.floor(x), bz = (int) Math.floor(z);
        int fy = (int) Math.floor(y);
        if (!w.isChunkLoaded(bx >> 4, bz >> 4)) return fy - 1;
        int startY = Math.min(fy + 1, w.getMaxHeight() - 1);
        int stop = Math.max(w.getMinHeight(), startY - 40);
        for (int yy = startY; yy >= stop; yy--) {
            Block b = w.getBlockAt(bx, yy, bz);
            if (b.isLiquid() || !b.isPassable()) return yy;
        }
        return fy - 1;
    }
}
