package com.fluxlauncher.mod.hud;

/**
 * High-performance, zero-allocation CPS tracker using ring buffers.
 * Maintains rolling 1-second timestamp windows for LMB and RMB.
 */
public class CpsTracker {

    private static final int BUFFER_SIZE = 128;

    private static final long[] leftClicks = new long[BUFFER_SIZE];
    private static int leftHead = 0;
    private static int leftCount = 0;

    private static final long[] rightClicks = new long[BUFFER_SIZE];
    private static int rightHead = 0;
    private static int rightCount = 0;

    public static synchronized void recordLeftClick() {
        leftClicks[leftHead] = System.currentTimeMillis();
        leftHead = (leftHead + 1) % BUFFER_SIZE;
        if (leftCount < BUFFER_SIZE) {
            leftCount++;
        }
    }

    public static synchronized void recordRightClick() {
        rightClicks[rightHead] = System.currentTimeMillis();
        rightHead = (rightHead + 1) % BUFFER_SIZE;
        if (rightCount < BUFFER_SIZE) {
            rightCount++;
        }
    }

    public static synchronized int getLeftCps() {
        return calculateCps(leftClicks, leftHead, leftCount, System.currentTimeMillis());
    }

    public static synchronized int getRightCps() {
        return calculateCps(rightClicks, rightHead, rightCount, System.currentTimeMillis());
    }

    public static synchronized int calculateCps(long[] buffer, int head, int count, long now) {
        long threshold = now - 1000L;
        int active = 0;
        for (int i = 0; i < count; i++) {
            int idx = (head - 1 - i + BUFFER_SIZE) % BUFFER_SIZE;
            if (buffer[idx] >= threshold) {
                active++;
            } else {
                break; // timestamps are monotonic
            }
        }
        return active;
    }

    public static synchronized void reset() {
        leftHead = 0;
        leftCount = 0;
        rightHead = 0;
        rightCount = 0;
    }
}
