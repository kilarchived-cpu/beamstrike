package dev.orbital.strike;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.kyori.adventure.title.Title;
import org.bukkit.Color;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.Player;

import java.time.Duration;

/** Particle / message helpers. Static config is refreshed on every reload. */
final class Fx {
    private Fx() {}

    static boolean force = true;
    static double quality = 1.0;
    static double beamStep = 4.0;

    static final int[] RED = {255, 40, 40};
    static final int[] FIRE_BEAM = {255, 80, 30};

    static void configure(Settings s) {
        force = s.forceLongDistance;
        quality = s.quality;
        beamStep = s.beamStep;
    }

    static int n(int base) {
        return Math.max(1, (int) Math.round(base * quality));
    }

    static void p(World w, Particle particle, double x, double y, double z, int count,
                  double ox, double oy, double oz, double speed, Object data) {
        w.spawnParticle(particle, x, y, z, count, ox, oy, oz, speed, data, force);
    }

    static Particle.DustOptions dust(int[] rgb, float size) {
        return new Particle.DustOptions(Color.fromRGB(rgb[0], rgb[1], rgb[2]), size);
    }

    /** red -> orange -> white */
    static int[] heat(double p) {
        p = Math.max(0, Math.min(1, p));
        if (p < 0.6) {
            double k = p / 0.6;
            return new int[]{255, (int) (30 + 120 * k), 30};
        }
        double k = (p - 0.6) / 0.4;
        return new int[]{255, (int) (150 + 105 * k), (int) (30 + 225 * k)};
    }

    /** Vertical laser. thick=false gives a thin targeting line. */
    static void beam(World w, double x, double z, double yFrom, double yTo, double radius,
                     int[] rgb, float size, boolean thick, double stepMul) {
        double step = beamStep * (thick ? stepMul : 1.6);
        Particle.DustOptions outer = dust(rgb, size);
        Particle.DustOptions core = dust(new int[]{255, 255, 255}, Math.max(1f, size * 0.8f));
        int i = 0;
        for (double y = yFrom; y <= yTo; y += step, i++) {
            if (thick) {
                p(w, Particle.REDSTONE, x, y, z, n(2), radius * 0.3, step * 0.3, radius * 0.3, 0, core);
                p(w, Particle.REDSTONE, x, y, z, n(3), radius, step * 0.4, radius, 0, outer);
                if (i % 3 == 0) {
                    // count 0 => offsets are a velocity: energy streaming down the beam
                    p(w, Particle.END_ROD, x, y, z, 0, 0.0, -1.0, 0.0, 1.4, null);
                }
                if (i % 5 == 0) {
                    p(w, Particle.ELECTRIC_SPARK, x, y, z, 1, radius, 0.5, radius, 0.1, null);
                }
            } else {
                p(w, Particle.REDSTONE, x, y, z, 1, radius * 0.1, 0.1, radius * 0.1, 0, outer);
            }
        }
    }

    static void ring(World w, double cx, double y, double cz, double radius, int points, Particle.DustOptions d) {
        int pts = n(points);
        for (int i = 0; i < pts; i++) {
            double a = 2 * Math.PI * i / pts;
            p(w, Particle.REDSTONE, cx + Math.cos(a) * radius, y, cz + Math.sin(a) * radius, 1, 0, 0, 0, 0, d);
        }
    }

    static void orb(World w, double x, double y, double z, double progress, int[] rgb) {
        double spread = 1.0 + 4.0 * (1.0 - progress);
        p(w, Particle.END_ROD, x, y, z, n(10), spread, spread, spread, 0.02, null);
        p(w, Particle.REDSTONE, x, y, z, n(4), 0.6, 0.6, 0.6, 0, dust(rgb, (float) (2.0 + 2.0 * progress)));
    }

    static void shock(World w, double cx, double y, double cz, double radius, int points) {
        int pts = n(points);
        for (int i = 0; i < pts; i++) {
            double a = 2 * Math.PI * i / pts;
            double c = Math.cos(a), s = Math.sin(a);
            p(w, Particle.CLOUD, cx + c * radius, y, cz + s * radius, 0, c, 0.1, s, 0.6, null);
        }
    }

    static void impact(World w, double x, double y, double z, double radius, boolean main) {
        double r = radius * 0.5;
        p(w, Particle.FLASH, x, y + 2, z, 1, 0, 0, 0, 0, null);
        p(w, Particle.FLASH, x, y + 6, z, 1, 2, 2, 2, 0, null);
        p(w, Particle.EXPLOSION_HUGE, x, y + 1, z, n(main ? 8 : 4), r * 0.7, 1.5, r * 0.7, 0, null);
        p(w, Particle.EXPLOSION_LARGE, x, y + 1, z, n(20), r, 2, r, 0, null);
        p(w, Particle.FLAME, x, y + 1, z, n(150), r, 2, r, 0.18, null);
        p(w, Particle.LAVA, x, y + 1, z, n(60), r, 1, r, 0, null);
        p(w, Particle.FIREWORKS_SPARK, x, y + 1, z, n(120), 1, 1, 1, 0.9, null);
        p(w, Particle.SMOKE_LARGE, x, y + 2, z, n(100), r, 3, r, 0.05, null);
        for (int i = 0; i < 8; i++) {
            double ox = (Math.random() - 0.5) * r, oz = (Math.random() - 0.5) * r;
            p(w, Particle.CAMPFIRE_COSY_SMOKE, x + ox, y + 1, z + oz, 0, 0.0, 1.0, 0.0, 0.35, null);
        }
    }

    static void lingering(World w, double x, double y, double z, double radius) {
        double r = radius * 0.4;
        p(w, Particle.SMOKE_LARGE, x, y + 2, z, n(10), r, 2, r, 0.03, null);
        p(w, Particle.FLAME, x, y + 1, z, n(12), r, 1, r, 0.04, null);
        p(w, Particle.FIREWORKS_SPARK, x, y + 1, z, n(6), r * 0.5, 1, r * 0.5, 0.4, null);
    }

    static Component legacy(String text) {
        return LegacyComponentSerializer.legacyAmpersand().deserialize(text);
    }

    static void title(Player p, String main, String sub, int inTicks, int stayTicks, int outTicks) {
        if ((main == null || main.isEmpty()) && (sub == null || sub.isEmpty())) return;
        p.showTitle(Title.title(legacy(main == null ? "" : main), legacy(sub == null ? "" : sub),
                Title.Times.times(Duration.ofMillis(inTicks * 50L), Duration.ofMillis(stayTicks * 50L),
                        Duration.ofMillis(outTicks * 50L))));
    }

    static void actionbar(Player p, String text) {
        if (text == null || text.isEmpty()) return;
        p.sendActionBar(legacy(text));
    }
}
