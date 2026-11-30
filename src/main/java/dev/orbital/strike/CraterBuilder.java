package dev.orbital.strike;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Hanging;
import org.bukkit.entity.Item;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/** Works out which blocks a strike destroys (a ragged ellipsoid crater plus a scorched shell). */
final class CraterBuilder {
    private CraterBuilder() {}

    static DestructionManager.Job build(OrbitalStrikePlugin plugin, World w, double cxD, int cy, double czD, double radius) {
        Settings s = plugin.settings();
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        long seed = rnd.nextLong();

        double rough = s.roughness;
        double ryDown = Math.max(1.0, radius * s.depthFactor);
        double ryUp = Math.max(1.0, radius * s.heightFactor);
        double shell = s.scorchEnabled ? s.scorchWidth : 0.0;
        double shellN = shell / radius;
        double reach = 1.0 + rough / 2.0 + shellN;

        int cx = (int) Math.floor(cxD);
        int cz = (int) Math.floor(czD);
        int rx = (int) Math.ceil(radius * reach) + 1;
        int minY = Math.max(w.getMinHeight() + 1, (int) Math.floor(cy - ryDown * reach) - 1);
        int maxY = Math.min(w.getMaxHeight() - 1, (int) Math.ceil(cy + ryUp * reach) + 1);

        List<DestructionManager.Op> ops = new ArrayList<>(4096);
        List<int[]> fires = DestructionManager.newFireList();

        for (int x = cx - rx; x <= cx + rx; x++) {
            double dx = (x + 0.5 - cxD) / radius;
            for (int z = cz - rx; z <= cz + rx; z++) {
                double dz = (z + 0.5 - czD) / radius;
                double h2 = dx * dx + dz * dz;
                if (h2 > reach * reach) continue;
                if (!w.isChunkLoaded(x >> 4, z >> 4)) continue;

                for (int y = minY; y <= maxY; y++) {
                    double dy = y + 0.5 - cy;
                    double ddy = dy / (dy < 0 ? ryDown : ryUp);
                    double d = Math.sqrt(h2 + ddy * ddy);
                    if (d > reach) continue;

                    double th = 1.0 + (noise(x >> 1, y >> 1, z >> 1, seed) - 0.5) * rough;
                    if (d > th + shellN) continue;

                    Block b = w.getBlockAt(x, y, z);
                    Material m = b.getType();
                    if (m.isAir() || s.isProtected(m)) continue;

                    if (d <= th) {
                        if (!s.breakLiquids && b.isLiquid()) continue;
                        ops.add(new DestructionManager.Op(x, y, z, (float) d, null,
                                s.edgePhysics && d > th * 0.82));
                    } else if (s.scorchEnabled && m.isSolid() && !b.isLiquid()
                            && rnd.nextDouble() < s.scorchChance) {
                        Material to = s.scorchBlocks.get(rnd.nextInt(s.scorchBlocks.size()));
                        ops.add(new DestructionManager.Op(x, y, z, (float) (d + 2.0), to, false));
                        if (s.fireEnabled && rnd.nextDouble() < s.fireChance) {
                            fires.add(new int[]{x, y + 1, z});
                        }
                    }
                }
            }
        }

        ops.sort(Comparator.comparingDouble((DestructionManager.Op o) -> o.d));
        if (ops.size() > s.maxBlocksPerStrike) {
            ops = new ArrayList<>(ops.subList(0, s.maxBlocksPerStrike));
        }
        if (fires.size() > 500) {
            fires = new ArrayList<>(fires.subList(0, 500));
        }

        if (s.clearEntities) {
            Location c = new Location(w, cxD, cy, czD);
            for (Entity e : w.getNearbyEntities(c, radius, Math.max(ryUp, ryDown), radius)) {
                if (e instanceof Hanging || e instanceof Item) {
                    Location el = e.getLocation();
                    double ex = (el.getX() - cxD) / radius;
                    double ez = (el.getZ() - czD) / radius;
                    double ey = (el.getY() - cy) / (el.getY() < cy ? ryDown : ryUp);
                    if (ex * ex + ez * ez + ey * ey <= 1.0) e.remove();
                }
            }
        }

        return new DestructionManager.Job(w, ops, fires);
    }

    private static double noise(int x, int y, int z, long seed) {
        long h = seed ^ (x * 0x9E3779B97F4A7C15L) ^ (y * 0xC2B2AE3D27D4EB4FL) ^ (z * 0x165667B19E3779F9L);
        h ^= (h >>> 33);
        h *= 0xff51afd7ed558ccdL;
        h ^= (h >>> 33);
        h *= 0xc4ceb9fe1a85ec53L;
        h ^= (h >>> 33);
        return (h >>> 11) * (1.0 / (1L << 53));
    }
}
