package com.xiaoeyv.chargex;

/**
 * 定长环形缓冲：只用基本类型数组存采样，零对象开销。
 * 14400 点 ≈ 4 小时（1s 一采），常驻内存约 314KB；满了覆盖最旧记录。
 */
public final class SampleRing {

    public static final int CAPACITY = 14400;

    private final long[] ts = new long[CAPACITY];
    private final float[] volt = new float[CAPACITY];
    private final float[] amp = new float[CAPACITY];
    private final float[] temp = new float[CAPACITY];
    /** 原始 BatteryManager 状态码，CSV 需要区分 full / not_charging / charging */
    private final byte[] status = new byte[CAPACITY];
    /** 电量百分比 0..100，-1 表示该帧无电量数据（用于充满时间外推与 CSV） */
    private final byte[] level = new byte[CAPACITY];

    private int size;
    private int head; // 下一个写入位置

    public synchronized void add(long timeMs, double v, double a, double t,
                                 int statusCode, int levelPercent) {
        ts[head] = timeMs;
        volt[head] = (float) v;
        amp[head] = (float) a;
        temp[head] = Double.isNaN(t) ? Float.NaN : (float) t;
        status[head] = (byte) statusCode;
        level[head] = (byte) (levelPercent < 0 || levelPercent > 100 ? -1 : levelPercent);
        head = (head + 1) % CAPACITY;
        if (size < CAPACITY) size++;
    }

    public synchronized int size() {
        return size;
    }

    public synchronized void clear() {
        size = 0;
        head = 0;
    }

    public synchronized boolean isEmpty() {
        return size == 0;
    }

    public synchronized long firstTs() {
        if (size == 0) return 0L;
        return ts[(head - size + CAPACITY) % CAPACITY];
    }

    public synchronized long lastTs() {
        if (size == 0) return 0L;
        return ts[(head - 1 + CAPACITY) % CAPACITY];
    }

    public synchronized int latestLevel() {
        if (size == 0) return -1;
        return level[(head - 1 + CAPACITY) % CAPACITY];
    }

    /**
     * 取不早于 cutoffMs 的最早一个有效电量采样，返回 {电量, 时间戳}；无则 null。
     * 供预计充满时间做线性外推。
     */
    public synchronized long[] oldestLevelSince(long cutoffMs) {
        if (size == 0) return null;
        int start = (head - size + CAPACITY) % CAPACITY;
        for (int i = 0; i < size; i++) {
            int idx = (start + i) % CAPACITY;
            if (ts[idx] >= cutoffMs && level[idx] >= 0) {
                return new long[]{level[idx], ts[idx]};
            }
        }
        return null;
    }

    /**
     * 把最近的 n 个点按 时间正序 拷进调用方复用的数组，返回实际条数。
     * 图表每帧调用，避免任何内存分配。
     */
    public synchronized int copyRecent(long[] outTs, float[] outV, float[] outA, float[] outT) {
        int n = Math.min(size, outTs.length);
        int start = (head - n + CAPACITY) % CAPACITY;
        for (int i = 0; i < n; i++) {
            int idx = (start + i) % CAPACITY;
            outTs[i] = ts[idx];
            outV[i] = volt[idx];
            outA[i] = amp[idx];
            outT[i] = temp[idx];
        }
        return n;
    }

    /**
     * 按时间窗口取点，窗口内点太多时按等间隔抽稀到 outTs.length。
     * 这样 5 分钟/15 分钟/1 小时共用同一组固定数组，不会因为拉长时间窗口
     * 把每一帧的绘制点数从 300 涨到 3600。
     *
     * @param cutoffMs 只取时间戳 >= cutoffMs 的点
     * @return 实际写入条数，按时间正序
     */
    public synchronized int copyWindow(long cutoffMs, long[] outTs,
                                       float[] outV, float[] outA, float[] outT) {
        if (size == 0 || outTs.length < 2) return 0;

        int start = (head - size + CAPACITY) % CAPACITY;
        int first = 0;
        while (first < size && ts[(start + first) % CAPACITY] < cutoffMs) {
            first++;
        }
        int count = size - first;
        if (count <= 0) return 0;

        int max = outTs.length;
        if (count <= max) {
            for (int i = 0; i < count; i++) {
                int idx = (start + first + i) % CAPACITY;
                outTs[i] = ts[idx];
                outV[i] = volt[idx];
                outA[i] = amp[idx];
                outT[i] = temp[idx];
            }
            return count;
        }

        // 首尾都保留，中间等间隔抽稀；Math.round 保证最后一项落在最后一个样本上。
        double step = (count - 1.0) / (max - 1.0);
        for (int i = 0; i < max; i++) {
            int offset = first + (int) Math.round(i * step);
            int idx = (start + offset) % CAPACITY;
            outTs[i] = ts[idx];
            outV[i] = volt[idx];
            outA[i] = amp[idx];
            outT[i] = temp[idx];
        }
        return max;
    }

    /** 导出用：返回按时间正序的副本 */
    public synchronized Snapshot snapshot() {
        Snapshot s = new Snapshot(size);
        int start = (head - size + CAPACITY) % CAPACITY;
        for (int i = 0; i < size; i++) {
            int idx = (start + i) % CAPACITY;
            s.ts[i] = ts[idx];
            s.volt[i] = volt[idx];
            s.amp[i] = amp[idx];
            s.temp[i] = temp[idx];
            s.status[i] = status[idx];
            s.level[i] = level[idx];
        }
        return s;
    }

    public static final class Snapshot {
        public final int size;
        public final long[] ts;
        public final float[] volt;
        public final float[] amp;
        public final float[] temp;
        public final byte[] status;
        public final byte[] level;

        Snapshot(int n) {
            this.size = n;
            this.ts = new long[n];
            this.volt = new float[n];
            this.amp = new float[n];
            this.temp = new float[n];
            this.status = new byte[n];
            this.level = new byte[n];
        }
    }
}
