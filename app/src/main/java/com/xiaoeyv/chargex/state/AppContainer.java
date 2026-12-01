package com.xiaoeyv.chargex.state;

import android.content.Context;

import com.xiaoeyv.chargex.ChargeXApp;
import com.xiaoeyv.chargex.HealthTracker;
import com.xiaoeyv.chargex.export.CsvExportCoordinator;

/** 应用作用域依赖图。没有 DI 框架，构造关系集中在这里。 */
public final class AppContainer {

    private final Context app;
    private final ChargeRepository repository = new ChargeRepository();
    private final HealthTracker health;
    private final DeviceProbeCoordinator deviceProbe;
    private final CsvExportCoordinator exporter;

    public AppContainer(Context ctx) {
        this.app = ctx.getApplicationContext();
        this.health = new HealthTracker(app);
        this.deviceProbe = new DeviceProbeCoordinator(app, repository, health);
        this.exporter = new CsvExportCoordinator(repository);
    }

    public ChargeRepository repository() {
        return repository;
    }

    public HealthTracker health() {
        return health;
    }

    public DeviceProbeCoordinator deviceProbe() {
        return deviceProbe;
    }

    public CsvExportCoordinator exporter() {
        return exporter;
    }

    public static AppContainer from(Context ctx) {
        return ChargeXApp.from(ctx).container();
    }
}
