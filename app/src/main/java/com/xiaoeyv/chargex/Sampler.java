package com.xiaoeyv.chargex;

import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;

import com.xiaoeyv.chargex.state.DeviceInfoProbe;

/**
 * 双通道采样聚合：sysfs 优先（秒级实时），官方 API 兜底/校准。
 */
public final class Sampler {

    private final Context app;
    private final BatterySource bat;
    private final SysfsSource sysfs;
    private final Reading reading = new Reading();

    /** sysfs 电流单位倍率：1=µA，1000=mA（由官方值或电荷计校准） */
    private int currentScale = 1;
    /**
     * 只有校准成功后才按 currentScale 解释 sysfs 电流。
     * 官方 CURRENT_NOW 不可用、电荷计又校不出来时，宁可显示“无数据”，
     * 也不能默认按 µA 解释 mA 节点（会静默缩小 1000 倍）。
     */
    private boolean currentUnitKnown;
    /** 电荷计校准现场：µAh + 单调时钟，用于在官方电流缺失时反推电流 */
    private long lastChargeUah = Long.MIN_VALUE;
    private long lastChargeMono;
    private int tick;

    /** 电池健康用的静态信息，只在构造时读一次（这些节点不会每秒变化） */
    private int designMah = -1;
    private int fullMah = -1;
    private int cycleCount = -1;

    /**
     * @param initial 已探测好的设备静态信息；由 DeviceProbeCoordinator 提供，Sampler 不再自行探测。
     */
    public Sampler(Context ctx, DeviceInfo initial) {
        this.app = ctx.getApplicationContext();
        this.bat = new BatterySource(app);
        this.sysfs = SysfsSource.detect();
        if (initial != null) {
            designMah = initial.designMah;
            fullMah = initial.fullMah;
            cycleCount = initial.cycles;
        }
    }

    /** 兼容旧调用；真正实现只有 {@link DeviceInfoProbe} 一份。 */
    @Deprecated
    public static DeviceInfo probeDevice(Context ctx, BatterySource bat) {
        return DeviceInfoProbe.probe(ctx, bat).info;
    }

    public int designMah() {
        return designMah;
    }

    public int fullMah() {
        return fullMah;
    }

    public int cycleCount() {
        return cycleCount;
    }

    public void onBatteryIntent(Intent i) {
        bat.set(i);
    }

    public BatterySource battery() {
        return bat;
    }

    public boolean sysfsAvailable() {
        return sysfs != null;
    }

    public String sysfsPath() {
        return sysfs == null ? "-" : sysfs.path();
    }

    /**
     * 官方 CURRENT_NOW 不可用时，用 CHARGE_COUNTER 的增量反推电流：
     * ΔµAh × 3_600_000 / Δms = µA。
     * 至少要跨 10 秒、电流至少 10mA，避免读数分辨率和瞬时抖动导致误判。
     */
    private void calibrateWithChargeCounter(long rawCurrent, long mono) {
        int chargeUahInt = bat.chargeCounterUah();
        if (PowerMath.isInvalid(chargeUahInt) || chargeUahInt <= 0) {
            lastChargeUah = Long.MIN_VALUE;
            lastChargeMono = 0;
            return;
        }
        long chargeUah = chargeUahInt;
        if (lastChargeUah == Long.MIN_VALUE || lastChargeMono <= 0) {
            lastChargeUah = chargeUah;
            lastChargeMono = mono;
            return;
        }

        long dt = mono - lastChargeMono;
        if (dt < 10_000L) return;

        double inferredUa = (chargeUah - lastChargeUah) * 3_600_000.0 / dt;
        if (Math.abs(inferredUa) >= 10_000
                && Math.abs(inferredUa) < Integer.MAX_VALUE) {
            int s = PowerMath.detectCurrentScale((int) Math.round(inferredUa), rawCurrent);
            if (s != 0) {
                currentScale = s;
                currentUnitKnown = true;
            }
        }
        lastChargeUah = chargeUah;
        lastChargeMono = mono;
    }

    public Reading sample() {
        long now = System.currentTimeMillis();
        long mono = SystemClock.elapsedRealtime();
        // 粘性广播由系统广播驱动；这里兜底定期刷新，防止个别机型不回调
        if ((tick++ % 5) == 0) bat.refresh(app);

        int status = bat.status();
        long mv = bat.voltageMv();
        long tenths = bat.tempTenths();
        int curUaInt = bat.currentNowUa();
        boolean officialValid = !PowerMath.isInvalid(curUaInt) && curUaInt != 0;
        long curUa = officialValid ? curUaInt : Long.MIN_VALUE;
        boolean usedSysfs = false;

        if (sysfs != null) {
            long v = PowerMath.sysfsVoltageToMv(sysfs.readLong(SysfsSource.NODE_VOLTAGE));
            if (v > 0) {
                mv = v;
                usedSysfs = true;
            }
            long t = PowerMath.sysfsTempToTenths(sysfs.readLong(SysfsSource.NODE_TEMP));
            if (t != Long.MIN_VALUE) {
                tenths = t;
                usedSysfs = true;
            }
            long c = sysfs.readLong(SysfsSource.NODE_CURRENT);
            if (c != Long.MIN_VALUE) {
                usedSysfs = true;
                if (c != 0) {
                    int s = PowerMath.detectCurrentScale(curUaInt, c);
                    if (s != 0) {
                        currentScale = s;
                        currentUnitKnown = true;
                    } else if (!currentUnitKnown) {
                        // 官方值不可用时，用电荷计增量做一次慢校准
                        calibrateWithChargeCounter(c, mono);
                    }
                    if (currentUnitKnown) {
                        curUa = c * currentScale;
                    } else if (!officialValid) {
                        // 单位未知且没有官方值：不猜，交给 UI 显示“无数据”
                        curUa = Long.MIN_VALUE;
                    }
                    // officialValid 且单位未知时保留官方电流，避免把唯一可用值丢掉
                }
            }
        }

        // 合理性校验：手机任何时刻功率都不会超过 300W，超了说明 sysfs 单位是 mA
        if (curUa != Long.MIN_VALUE && mv > 0 && currentScale == 1 && currentUnitKnown) {
            double w = Math.abs(PowerMath.watt(mv, curUa));
            if (w > 300) {
                currentScale = 1000;
                curUa = Math.round(curUa / 1000.0);
            }
        }

        int plugged = bat.plugged();
        long normUa = curUa == Long.MIN_VALUE
                ? Long.MIN_VALUE
                : PowerMath.normalizeCurrentUa(curUa, status, false);
        // 拔掉充电器后一律按放电处理：部分 ROM 的 current_now 是绝对值，符号不可信
        normUa = PowerMath.forceDischargeWhenUnplugged(normUa, plugged, status);

        reading.timeMs = now;
        reading.elapsedMs = mono;
        reading.volt = mv > 0 ? PowerMath.mvToVolt(mv) : Double.NaN;
        reading.amp = normUa == Long.MIN_VALUE ? Double.NaN : PowerMath.uaToAmp(normUa);
        reading.tempC = tenths == Long.MIN_VALUE ? Double.NaN : PowerMath.tenthsToCelsius(tenths);
        reading.status = status;
        reading.plugged = plugged;
        reading.health = bat.health();
        reading.level = bat.level();
        reading.sysfs = usedSysfs;
        reading.rawCurUa = curUa;
        reading.rawVoltMv = mv;
        reading.rawTempTenths = tenths;

        return reading;
    }

}
