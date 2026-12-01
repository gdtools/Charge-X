package com.xiaoeyv.chargex.state;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import com.xiaoeyv.chargex.HealthTracker;

/** 去重设备探测，并把结果一次性写入仓库与健康模块。 */
public final class DeviceProbeCoordinator {

    private final Context app;
    private final ChargeRepository repository;
    private final HealthTracker health;
    private final Handler main = new Handler(Looper.getMainLooper());
    private volatile DeviceInfoProbe.Result result;

    public DeviceProbeCoordinator(Context app, ChargeRepository repository, HealthTracker health) {
        this.app = app;
        this.repository = repository;
        this.health = health;
    }

    /** 调用方必须在后台线程执行；结果缓存后重复调用不再探测。 */
    public DeviceInfoProbe.Result ensure() {
        if (result == null) {
            synchronized (this) {
                if (result == null) {
                    DeviceInfoProbe.Result r = DeviceInfoProbe.probe(app);
                    repository.setDevice(r.info);
                    health.setDeviceInfo(r.info.designMah, r.info.fullMah, r.info.cycles,
                            r.healthCode, r.info.sohPct);
                    result = r;
                }
            }
        }
        return result;
    }

    public void ensureAsync(final Runnable onDone) {
        new Thread(() -> {
            try {
                ensure();
            } finally {
                if (onDone != null) main.post(onDone);
            }
        }, "charge-device-probe").start();
    }
}
