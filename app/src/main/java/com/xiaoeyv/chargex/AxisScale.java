package com.xiaoeyv.chargex;

/**
 * 纵轴刻度算法：把"数据真实范围"变成"人能读的整数格"。
 *
 * 如果直接用 min/max 当刻度，会得到 4.352 / 4.216 / 4.081 这种读数，
 * 一屏里没人愿意做这种心算。这里把步长吸附到 1 / 2 / 2.5 / 5 / 10 × 10ⁿ，
 * 刻度就变成 3.8 / 4.0 / 4.2 / 4.4 这种一眼能读的值。
 *
 * 纯函数，无 android 依赖，可直接单测。
 */
public final class AxisScale {

    private static final float[] NICE = {1f, 2f, 2.5f, 5f, 10f};
    private static final int MAX_TICKS = 6;

    private AxisScale() {
    }

    /**
     * @param dataMin 数据最小值
     * @param dataMax 数据最大值
     * @param minSpan 最小可视跨度（数据太平坦时用它撑开，避免把噪声放大成剧烈波动）
     * @param ticks   期望的格子数（实际可能多一格，取决于吸附结果）
     * @return {下限, 上限, 步长}
     */
    public static float[] compute(float dataMin, float dataMax, float minSpan, int ticks) {
        return compute(dataMin, dataMax, minSpan, ticks, false);
    }

    /**
     * @param zeroBased true 表示 0 是有意义的边界（功率/电流）：
     *                  数据很平时，全正只向上扩展、全负只向下扩展，
     *                  避免为了对称而把 0 另一侧也画进来。
     */
    public static float[] compute(float dataMin, float dataMax, float minSpan, int ticks,
                                  boolean zeroBased) {
        float min = dataMin;
        float max = dataMax;
        if (max < min) {
            float t = min;
            min = max;
            max = t;
        }
        if (Float.isNaN(min) || Float.isNaN(max) || Float.isInfinite(min) || Float.isInfinite(max)) {
            min = 0f;
            max = Math.max(minSpan, 1f);
        }

        float span = max - min;
        if (span < minSpan) {
            if (zeroBased && min >= 0f) {
                // 全正数据只向上扩，不从 0 下面借空间
                max = min + minSpan;
            } else if (zeroBased && max <= 0f) {
                // 全负数据只向下扩
                min = max - minSpan;
            } else {
                // 电压/温度这类没有自然零点的指标，仍以数据中点展开
                float mid = (min + max) / 2f;
                min = mid - minSpan / 2f;
                max = mid + minSpan / 2f;
            }
            span = max - min;
        }

        // 不再做 10% 对称留白：上下界由 floor/ceil 自然吸附，
        // 单侧极值不会把另一侧撑出一大块空白。
        float step = chooseStep(span, ticks);
        float low = (float) (Math.floor(min / step) * step);
        float high = (float) (Math.ceil(max / step) * step);
        if (high - low < step) high = low + step;

        // 极端情况下仍保证刻度不过密
        int guard = 0;
        while (Math.round((high - low) / step) > MAX_TICKS && guard++ < 8) {
            step = niceCeil(step * 1.5f);
            low = (float) (Math.floor(min / step) * step);
            high = (float) (Math.ceil(max / step) * step);
        }

        return new float[]{round(low), round(high), round(step)};
    }

    /**
     * 在 1/2/2.5/5/10 × 10ⁿ 里选一个步长，让格数尽量接近期望值。
     *
     * 旧实现直接 niceCeil(span/ticks)，跨度 100 时会选 50，只画出 3 条线，
     * 上方留出 50 的空档；这里改成在候选步长里选格数最接近 ticks 的。
     */
    private static float chooseStep(float span, int ticks) {
        if (span <= 0f || Float.isNaN(span)) return 1f;
        int target = Math.max(1, ticks);
        float ideal = span / target;
        float base = (float) Math.pow(10, Math.floor(Math.log10(ideal)));
        float[] factors = {1f, 2f, 2.5f, 5f, 10f};
        float best = 0f;
        float bestScore = Float.MAX_VALUE;
        for (float f : factors) {
            float candidate = f * base;
            if (candidate <= 0f) continue;
            int intervals = (int) Math.ceil(span / candidate);
            if (intervals > MAX_TICKS) continue;
            float score = Math.abs(intervals - target);
            // 分数相同选更小的步长，宁可多一条线，也不要上方空一大块
            if (score < bestScore - 1e-6f
                    || (Math.abs(score - bestScore) <= 1e-6f && candidate < best)) {
                best = candidate;
                bestScore = score;
            }
        }
        return best > 0f ? best : niceCeil(ideal);
    }

    /** 向上取整到 1/2/2.5/5/10 × 10ⁿ */
    static float niceCeil(float v) {
        if (v <= 0f || Float.isNaN(v)) return 1f;
        float exp = (float) Math.floor(Math.log10(v));
        float base = (float) Math.pow(10, exp);
        float f = v / base;
        for (float n : NICE) {
            if (f <= n + 1e-4f) return n * base;
        }
        return 10f * base;
    }

    /** 刻度文字用几位小数：由步长决定，避免 "4.0" 和 "4.00" 混排 */
    public static int decimalsFor(float step) {
        if (step <= 0f) return 0;
        if (step >= 10f) return 0;
        int digits = 0;
        float s = step;
        while (s < 1f - 1e-4f && digits < 4) {
            s *= 10f;
            digits++;
        }
        // s 落在 [1,10)：整数则当前位数够用，带小数（2.5）再多一位
        if (Math.abs(s - Math.rint(s)) < 1e-3f) return digits;
        return Math.min(4, digits + 1);
    }

    /** 去掉 float 累积误差（3.8000002 → 3.8） */
    private static float round(float v) {
        return Math.round(v * 1e6f) / 1e6f;
    }
}
