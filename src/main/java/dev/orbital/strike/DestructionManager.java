package dev.orbital.strike;

import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/**
 * Applies queued block changes under a per-second block cap and a per-tick time budget,
 * so huge craters never freeze the server.
 */
final class DestructionManager {

    static final class Op {
        final int x, y, z;
        final float d;
        final Material to;      // null = air
        final boolean physics;

        Op(int x, int y, int z, float d, Material to, boolean physics) {
            this.x = x; this.y = y; this.z = z; this.d = d; this.to = to; this.physics = physics;
        }
    }

    static final class Job {
        final World world;
        final List<Op> ops;
        final List<int[]> fires;
        int index = 0;
        int fireIndex = 0;

        Job(World world, List<Op> ops, List<int[]> fires) {
            this.world = world; this.ops = ops; this.fires = fires;
        }
    }

    private final ArrayDeque<Job> jobs = new ArrayDeque<>();
    private double tokens = 0;
    private long totalChanged = 0;

    void submit(Job job) {
        jobs.addLast(job);
    }

    void clear() {
        jobs.clear();
    }

    long totalChanged() {
        return totalChanged;
    }

    int pendingBlocks() {
        int sum = 0;
        for (Job j : jobs) sum += (j.ops.size() - j.index) + (j.fires.size() - j.fireIndex);
        return sum;
    }

    void tick(Settings s) {
        tokens = Math.min(tokens + s.maxBlocksPerSecond / 20.0, Math.max(s.maxBlocksPerSecond / 10.0, 50));
        if (jobs.isEmpty()) return;

        long deadline = System.nanoTime() + s.maxMsPerTick * 1_000_000L;
        int budget = (int) tokens;
        int used = 0;
        Job j = jobs.peekFirst();

        while (j != null && used < budget) {
            if (System.nanoTime() > deadline) break;
            World w = j.world;
            if (j.index < j.ops.size()) {
                Op op = j.ops.get(j.index++);
                if (!w.isChunkLoaded(op.x >> 4, op.z >> 4)) continue;
                Block b = w.getBlockAt(op.x, op.y, op.z);
                Material cur = b.getType();
                if (cur.isAir() || s.isProtected(cur)) continue;
                b.setType(op.to == null ? Material.AIR : op.to, op.physics);
                used++;
            } else if (j.fireIndex < j.fires.size()) {
                int[] f = j.fires.get(j.fireIndex++);
                if (!w.isChunkLoaded(f[0] >> 4, f[2] >> 4)) continue;
                Block b = w.getBlockAt(f[0], f[1], f[2]);
                if (b.getType() == Material.AIR && b.getRelative(BlockFace.DOWN).getType().isSolid()) {
                    b.setType(Material.FIRE, false);
                    used++;
                }
            } else {
                jobs.pollFirst();
                j = jobs.peekFirst();
            }
        }
        tokens -= used;
        totalChanged += used;
    }

    static List<int[]> newFireList() {
        return new ArrayList<>();
    }
}
