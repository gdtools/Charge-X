package com.xiaoeyv.chargex;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.xiaoeyv.chargex.policy.ChargeStatePolicy;

import org.junit.Test;

public class ChargeStatePolicyTest {

    @Test
    public void classifiesByPowerThresholds() {
        assertEquals(ChargeStatePolicy.Kind.SUPER, ChargeStatePolicy.kind(
                reading(PowerMath.STATUS_CHARGING, 4.5, 5.0, 1)));
        assertEquals(ChargeStatePolicy.Kind.FAST, ChargeStatePolicy.kind(
                reading(PowerMath.STATUS_CHARGING, 4.5, 2.0, 1)));
        assertEquals(ChargeStatePolicy.Kind.NORMAL, ChargeStatePolicy.kind(
                reading(PowerMath.STATUS_CHARGING, 4.5, 0.8, 1)));
        assertEquals(ChargeStatePolicy.Kind.TRICKLE, ChargeStatePolicy.kind(
                reading(PowerMath.STATUS_CHARGING, 4.5, 0.1, 1)));
    }

    @Test
    public void keepsSignAndNoDataSemantics() {
        assertEquals(ChargeStatePolicy.Kind.DISCHARGE, ChargeStatePolicy.kind(
                reading(PowerMath.STATUS_DISCHARGING, 4.2, -1.0, 0)));
        assertEquals(ChargeStatePolicy.Kind.FULL, ChargeStatePolicy.kind(
                reading(PowerMath.STATUS_FULL, 4.2, 0.0, 1)));
        Reading empty = new Reading();
        assertEquals(ChargeStatePolicy.Kind.NO_DATA, ChargeStatePolicy.kind(empty));
    }

    @Test
    public void chargingNeedPositiveCurrentAboveNoiseFloor() {
        assertTrue(ChargeStatePolicy.isCharging(
                reading(PowerMath.STATUS_CHARGING, 4.2, 0.06, 1)));
        assertFalse(ChargeStatePolicy.isCharging(
                reading(PowerMath.STATUS_CHARGING, 4.2, 0.01, 1)));
        assertFalse(ChargeStatePolicy.isCharging(
                reading(PowerMath.STATUS_CHARGING, 4.2, Double.NaN, 1)));
    }

    private static Reading reading(int status, double volt, double amp, int plugged) {
        Reading r = new Reading();
        r.status = status;
        r.volt = volt;
        r.amp = amp;
        r.plugged = plugged;
        return r;
    }
}
