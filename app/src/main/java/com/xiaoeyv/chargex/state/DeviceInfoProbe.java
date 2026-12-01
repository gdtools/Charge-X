package com.xiaoeyv.chargex.state;

import android.content.Context;

import com.xiaoeyv.chargex.BatterySource;
import com.xiaoeyv.chargex.DeviceInfo;
import com.xiaoeyv.chargex.PowerMath;
import com.xiaoeyv.chargex.PowerProfileSource;
import com.xiaoeyv.chargex.SysfsSource;

import java.util.Map;

/** 设备静态信息探测的唯一实现，避免 Activity 与 Sampler 各探一遍。 */
public final class DeviceInfoProbe {

    private DeviceInfoProbe() {
    }

    public static final class Result {
        public final DeviceInfo info;
        public final int healthCode;

        Result(DeviceInfo info, int healthCode) {
            this.info = info;
            this.healthCode = healthCode;
        }
    }

    public static Result probe(Context ctx) {
        return probe(ctx, new BatterySource(ctx));
    }

    public static Result probe(Context ctx, BatterySource bat) {
        DeviceInfo d = new DeviceInfo();
        SysfsSource sysfs = SysfsSource.detect();

        if (sysfs != null) {
            d.batteryPath = sysfs.path();
            Map<String, String> ue = sysfs.readUevent();

            d.name = SysfsSource.ueText(ue, "NAME");
            d.statusText = SysfsSource.ueText(ue, "STATUS");
            d.healthText = SysfsSource.ueText(ue, "HEALTH");

            d.technology = sysfs.readText(SysfsSource.NODE_TECHNOLOGY);
            if (d.technology == null) d.technology = SysfsSource.ueText(ue, "TECHNOLOGY");

            int design = PowerMath.chargeToMah(sysfs.readLong(SysfsSource.NODE_CHARGE_FULL_DESIGN));
            if (design > 0) {
                d.designSource = "sysfs";
            } else {
                design = PowerMath.chargeToMah(SysfsSource.ueLong(ue, "CHARGE_FULL_DESIGN"));
                if (design > 0) d.designSource = "uevent";
            }
            d.designMah = design;

            int full = PowerMath.chargeToMah(sysfs.readLong(SysfsSource.NODE_CHARGE_FULL));
            if (full <= 0) full = PowerMath.chargeToMah(SysfsSource.ueLong(ue, "CHARGE_FULL"));
            d.fullMah = full;

            long c = sysfs.readLong(SysfsSource.NODE_CYCLE_COUNT);
            if (c <= 0) c = SysfsSource.ueLong(ue, "CYCLE_COUNT");
            if (c > 0 && c < 100_000) d.cycles = (int) c;
        }

        if (bat != null) {
            if (d.technology == null) d.technology = bat.technology();
            if (d.cycles < 0) d.cycles = bat.cycleCount();
            d.maxChargingUa = bat.maxChargingUa();
            d.maxChargingUv = bat.maxChargingUv();
        }

        if (d.designMah <= 0 && ctx != null) {
            int pp = PowerProfileSource.batteryCapacityMah(ctx);
            if (pp > 0) {
                d.designMah = pp;
                d.designSource = "power_profile";
            }
        }

        d.chargerPath = SysfsSource.chargerDir();
        d.chargerMaxMv = SysfsSource.chargerMaxVoltageMv();
        d.chargerMaxMa = SysfsSource.chargerMaxCurrentMa();
        d.sohPct = SysfsSource.probeSohPct();
        return new Result(d, bat == null ? -1 : bat.health());
    }
}
