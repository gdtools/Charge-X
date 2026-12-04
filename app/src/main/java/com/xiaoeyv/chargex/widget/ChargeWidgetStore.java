package com.xiaoeyv.chargex.widget;

import android.content.Context;
import android.content.SharedPreferences;

import com.xiaoeyv.chargex.Reading;

/**
 * 小组件快照：Service 定期写入，桌面进程重启后仍能显示上一次读数。
 * 因为桌面组件可能在没有 Activity/Service 的情况下被拉起，不能只依赖内存仓库。
 */
final class ChargeWidgetStore {

    private static final String PREFS = "charge_widget";
    private static final String KEY_TIME = "time";
    private static final String KEY_VOLT = "volt";
    private static final String KEY_AMP = "amp";
    private static final String KEY_TEMP = "temp";
    private static final String KEY_LEVEL = "level";
    private static final String KEY_STATUS = "status";
    private static final String KEY_PLUGGED = "plugged";
    private static final String KEY_RUNNING = "running";

    private ChargeWidgetStore() {
    }

    static void save(Context ctx, Reading r, boolean running) {
        save(ctx, from(r, running));
    }

    static void save(Context ctx, Snapshot s) {
        SharedPreferences.Editor e = prefs(ctx).edit().putBoolean(KEY_RUNNING, s.running);
        if (!s.hasData()) {
            e.putLong(KEY_TIME, 0L)
                    .putFloat(KEY_VOLT, Float.NaN)
                    .putFloat(KEY_AMP, Float.NaN)
                    .putFloat(KEY_TEMP, Float.NaN)
                    .putInt(KEY_LEVEL, -1)
                    .putInt(KEY_STATUS, 1)
                    .putInt(KEY_PLUGGED, 0);
        } else {
            e.putLong(KEY_TIME, s.timeMs)
                    .putFloat(KEY_VOLT, (float) s.volt)
                    .putFloat(KEY_AMP, (float) s.amp)
                    .putFloat(KEY_TEMP, (float) s.tempC)
                    .putInt(KEY_LEVEL, s.level)
                    .putInt(KEY_STATUS, s.status)
                    .putInt(KEY_PLUGGED, s.plugged);
        }
        e.apply();
    }

    static Snapshot load(Context ctx) {
        SharedPreferences p = prefs(ctx);
        Snapshot s = new Snapshot();
        s.timeMs = p.getLong(KEY_TIME, 0L);
        s.volt = p.getFloat(KEY_VOLT, Float.NaN);
        s.amp = p.getFloat(KEY_AMP, Float.NaN);
        s.tempC = p.getFloat(KEY_TEMP, Float.NaN);
        s.level = p.getInt(KEY_LEVEL, -1);
        s.status = p.getInt(KEY_STATUS, 1);
        s.plugged = p.getInt(KEY_PLUGGED, 0);
        s.running = p.getBoolean(KEY_RUNNING, false);
        return s;
    }

    static Snapshot from(Reading r, boolean running) {
        Snapshot s = new Snapshot();
        s.running = running;
        if (r != null) {
            s.timeMs = r.timeMs;
            s.volt = r.volt;
            s.amp = r.amp;
            s.tempC = r.tempC;
            s.level = r.level;
            s.status = r.status;
            s.plugged = r.plugged;
        }
        return s;
    }

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    static final class Snapshot {
        long timeMs;
        double volt;
        double amp;
        double tempC;
        int level;
        int status;
        int plugged;
        boolean running;

        void copyFrom(Snapshot o) {
            timeMs = o.timeMs;
            volt = o.volt;
            amp = o.amp;
            tempC = o.tempC;
            level = o.level;
            status = o.status;
            plugged = o.plugged;
            running = o.running;
        }

        boolean hasData() {
            return timeMs > 0L;
        }

        double powerW() {
            if (Double.isNaN(volt) || Double.isNaN(amp)) return Double.NaN;
            return volt * amp;
        }
    }
}
