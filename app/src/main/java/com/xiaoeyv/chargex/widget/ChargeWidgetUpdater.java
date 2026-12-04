package com.xiaoeyv.chargex.widget;

import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Context;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.View;
import android.widget.RemoteViews;

import com.xiaoeyv.chargex.PowerMath;
import com.xiaoeyv.chargex.R;
import com.xiaoeyv.chargex.Reading;
import com.xiaoeyv.chargex.navigation.AppNavigator;
import com.xiaoeyv.chargex.policy.ChargeStatePolicy;

/**
 * 小组件渲染与刷新节流。
 *
 * 桌面组件不必每秒重绘，5 秒已经足够；持久化再降到 30 秒一次，
 * 避免 SharedPreferences 写得太频繁。
 *
 * 尺寸变化必须用最新的内存快照重绘，否则会读到 30 秒前的持久化数据，
 * 表现为「换个尺寸就变回旧状态」。
 */
public final class ChargeWidgetUpdater {

    private static final long WIDGET_INTERVAL_MS = 5_000L;
    private static final long STORE_INTERVAL_MS = 30_000L;
    /** 超过这个高度就换用填充式布局，避免拉伸后下半截空白 */
    private static final int TALL_MIN_HEIGHT_DP = 140;

    private static volatile ChargeWidgetStore.Snapshot liveSnapshot;
    private static long lastWidgetAt;
    private static long lastStoreAt;

    private ChargeWidgetUpdater() {
    }

    /** 采样线程发布到主线程后调用；只更新内存快照和 RemoteViews。 */
    public static void onSample(Context ctx, Reading r, boolean running) {
        ChargeWidgetStore.Snapshot snap = ChargeWidgetStore.from(r, running);
        liveSnapshot = snap;
        long now = SystemClock.elapsedRealtime();
        if (lastStoreAt == 0L || now - lastStoreAt >= STORE_INTERVAL_MS) {
            ChargeWidgetStore.save(ctx, snap);
            lastStoreAt = now;
        }
        if (lastWidgetAt == 0L || now - lastWidgetAt >= WIDGET_INTERVAL_MS) {
            updateAll(ctx, snap);
            lastWidgetAt = now;
        }
    }

    /** 开始/停止记录时立即写入并刷新，同时保留已有读数，不退回「正在读取」。 */
    public static void onRunning(Context ctx, Reading r, boolean running) {
        ChargeWidgetStore.Snapshot snap = ChargeWidgetStore.from(r, running);
        ChargeWidgetStore.Snapshot fallback = liveSnapshot != null
                ? liveSnapshot : ChargeWidgetStore.load(ctx);
        if (!snap.hasData() && fallback.hasData()) {
            snap.copyFrom(fallback);
            snap.running = running;
        }
        liveSnapshot = snap;
        ChargeWidgetStore.save(ctx, snap);
        long now = SystemClock.elapsedRealtime();
        lastStoreAt = now;
        lastWidgetAt = now;
        updateAll(ctx, snap);
    }

    /** AppWidgetProvider 收到更新时优先用内存中的最新快照。 */
    public static void updateAll(Context ctx) {
        updateAll(ctx, latestSnapshot(ctx));
    }

    /** 桌面拖动改变尺寸后，按新尺寸重新选择布局。 */
    public static void updateWidget(Context ctx, AppWidgetManager mgr, int id) {
        updateWidget(ctx, mgr, id, latestSnapshot(ctx));
    }

    private static ChargeWidgetStore.Snapshot latestSnapshot(Context ctx) {
        ChargeWidgetStore.Snapshot snap = liveSnapshot;
        return snap != null ? snap : ChargeWidgetStore.load(ctx);
    }

    private static void updateAll(Context ctx, ChargeWidgetStore.Snapshot snap) {
        AppWidgetManager mgr = AppWidgetManager.getInstance(ctx);
        int[] ids = mgr.getAppWidgetIds(new ComponentName(ctx, ChargeWidgetProvider.class));
        for (int id : ids) {
            updateWidget(ctx, mgr, id, snap);
        }
    }

    private static void updateWidget(Context ctx, AppWidgetManager mgr, int id,
                                     ChargeWidgetStore.Snapshot snap) {
        int layout = isTall(mgr.getAppWidgetOptions(id))
                ? R.layout.widget_charge_tall
                : R.layout.widget_charge;
        mgr.updateAppWidget(id, build(ctx, snap, layout));
    }

    private static boolean isTall(Bundle options) {
        if (options == null) return false;
        int minH = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0);
        int maxH = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, minH);
        return Math.max(minH, maxH) >= TALL_MIN_HEIGHT_DP;
    }

    private static RemoteViews build(Context ctx, ChargeWidgetStore.Snapshot s, int layoutId) {
        RemoteViews v = new RemoteViews(ctx.getPackageName(), layoutId);
        v.setOnClickPendingIntent(R.id.widget_root, AppNavigator.openApp(ctx));

        boolean hasData = s.hasData();
        double w = s.powerW();
        boolean hasPower = hasData && !Double.isNaN(w);

        v.setTextViewText(R.id.widget_status, statusLabel(s));
        v.setTextColor(R.id.widget_status, ctx.getColor(statusColor(s)));

        v.setTextViewText(R.id.widget_power, hasPower ? PowerMath.fmt(w, 2) : "--");
        v.setTextViewText(R.id.widget_power_unit, "W");
        v.setViewVisibility(R.id.widget_power_unit, hasPower ? View.VISIBLE : View.GONE);

        if (!hasData) {
            v.setTextViewText(R.id.widget_detail, s.running ? "正在读取电池数据…" : "打开 App 开始记录");
            v.setTextViewText(R.id.widget_extra, "");
            v.setViewVisibility(R.id.widget_level, View.GONE);
            return v;
        }

        v.setTextViewText(R.id.widget_detail,
                "电压 " + fmt(s.volt, 2) + " V  ·  电流 " + fmt(s.amp, 2) + " A");

        StringBuilder extra = new StringBuilder();
        if (s.level >= 0) extra.append("电量 ").append(s.level).append("%");
        if (!Double.isNaN(s.tempC)) {
            if (extra.length() > 0) extra.append("  ·  ");
            extra.append(fmt(s.tempC, 1)).append("°C");
        }
        if (extra.length() == 0) extra.append("实时电池读数");
        v.setTextViewText(R.id.widget_extra, extra);

        if (s.level >= 0) {
            v.setProgressBar(R.id.widget_level, 100, s.level, false);
            v.setViewVisibility(R.id.widget_level, View.VISIBLE);
        } else {
            v.setViewVisibility(R.id.widget_level, View.GONE);
        }
        return v;
    }

    private static String statusLabel(ChargeWidgetStore.Snapshot s) {
        if (!s.running) return s.hasData() ? "已停止" : "未记录";
        if (!s.hasData()) return "正在读取";
        if (s.status == PowerMath.STATUS_FULL) return "已充满";
        if (isDischarging(s)) return "放电";
        if (s.plugged == 0) return "未充电";

        double w = s.powerW();
        if (Double.isNaN(w)) return "充电中";
        if (w >= ChargeStatePolicy.W_SUPER) return "超级快充";
        if (w >= ChargeStatePolicy.W_FAST) return "快充";
        if (w >= ChargeStatePolicy.W_NORMAL) return "充电中";
        return "涓流";
    }

    private static int statusColor(ChargeWidgetStore.Snapshot s) {
        if (!s.running || !s.hasData()) return R.color.text_tertiary;
        if (s.status == PowerMath.STATUS_FULL) return R.color.energy_text;
        if (isDischarging(s)) return R.color.warn_text;
        if (s.plugged != 0) return R.color.energy_text;
        return R.color.text_secondary;
    }

    private static boolean isDischarging(ChargeWidgetStore.Snapshot s) {
        return s.amp < -ChargeStatePolicy.MIN_CHARGING_AMP
                || s.status == PowerMath.STATUS_DISCHARGING;
    }

    private static String fmt(double v, int digits) {
        return Double.isNaN(v) ? "--" : PowerMath.fmt(v, digits);
    }
}
