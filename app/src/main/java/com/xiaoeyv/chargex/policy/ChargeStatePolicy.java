package com.xiaoeyv.chargex.policy;

import com.xiaoeyv.chargex.PowerMath;
import com.xiaoeyv.chargex.Reading;

/** 充电状态与快充分档的唯一口径（纯 JVM，可单测）。 */
public final class ChargeStatePolicy {

    public static final double MIN_CHARGING_AMP = 0.05;
    public static final double W_SUPER = 18.0;
    public static final double W_FAST = 7.5;
    public static final double W_NORMAL = 2.0;

    public enum Kind { SUPER, FAST, NORMAL, FULL, DISCHARGE, NO_DATA, TRICKLE, IDLE }

    private ChargeStatePolicy() {
    }

    public static boolean isCharging(int status) {
        return PowerMath.isCharging(status);
    }

    public static boolean isCharging(Reading r) {
        return r != null && isCharging(r.status)
                && !Double.isNaN(r.amp) && r.amp > MIN_CHARGING_AMP;
    }

    public static Kind kind(Reading r) {
        if (r == null) return Kind.NO_DATA;
        double w = r.powerW();
        if (r.status == PowerMath.STATUS_FULL) return Kind.FULL;
        if (!Double.isNaN(r.amp) && r.amp < 0) return Kind.DISCHARGE;
        if (r.status == PowerMath.STATUS_DISCHARGING) return Kind.DISCHARGE;
        if (Double.isNaN(w)) return Kind.NO_DATA;
        if (w >= W_SUPER) return Kind.SUPER;
        if (w >= W_FAST) return Kind.FAST;
        if (w >= W_NORMAL) return Kind.NORMAL;
        if (r.plugged != 0) return Kind.TRICKLE;
        return Kind.IDLE;
    }

    public static boolean isNotCharging(Kind kind) {
        return kind == Kind.DISCHARGE || kind == Kind.NO_DATA || kind == Kind.IDLE;
    }
}
