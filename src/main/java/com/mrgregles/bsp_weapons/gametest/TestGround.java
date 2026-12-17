package com.mrgregles.bsp_weapons.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;

/**
 * A shot is never followed into ground the server is not running ({@code LaserBoltEntity.tick}), and a test's ground can
 * come up a few ticks after the test starts: a test that fires runs its body through {@link #whenRunning} so that no
 * shot is ended at a chunk edge by the test server instead of by what the test is about.
 */
public final class TestGround {
    /** The empty template's width along x and z. */
    private static final int SIZE = 24;

    private TestGround() {
    }

    /**
     * Runs {@code body} once, on the first tick on which every chunk of the test's area is running. It runs as a step of
     * a sequence, never inside {@code onEachTick}, so the body may schedule its own ticks and checks; a failed check in
     * it fails the test at once. Sequences run after the tick's scheduled checks, so what the body schedules starts a tick
     * later than it would at the test's start: an {@code onEachTick} it sets first runs on the next tick, and twice there,
     * and a sequence it starts first runs on the next tick. A failure other than a check is reported with its cause.
     */
    public static void whenRunning(GameTestHelper h, Runnable body) {
        h.startSequence().thenWaitUntil(() -> h.assertTrue(running(h), "the test's ground is running")).thenExecute(() -> {
            try {
                body.run();
            } catch (GameTestAssertException e) {
                throw e;
            } catch (RuntimeException e) {
                StackTraceElement[] at = e.getStackTrace();
                GameTestAssertException failed = new GameTestAssertException(e + (at.length > 0 ? " at " + at[0] : ""));
                failed.initCause(e);
                throw failed;
            }
        });
    }

    /** Whether every chunk the test's area lies in is running entities. */
    public static boolean running(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos a = h.absolutePos(BlockPos.ZERO), b = h.absolutePos(new BlockPos(SIZE - 1, 0, SIZE - 1));
        int x0 = Math.min(a.getX(), b.getX()) >> 4, x1 = Math.max(a.getX(), b.getX()) >> 4;
        int z0 = Math.min(a.getZ(), b.getZ()) >> 4, z1 = Math.max(a.getZ(), b.getZ()) >> 4;
        for (int cx = x0; cx <= x1; cx++) {
            for (int cz = z0; cz <= z1; cz++) {
                if (!level.isPositionEntityTicking(new BlockPos(cx << 4, a.getY(), cz << 4))) return false;
            }
        }
        return true;
    }
}
