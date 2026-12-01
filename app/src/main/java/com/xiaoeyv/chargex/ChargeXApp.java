package com.xiaoeyv.chargex;

import android.app.Application;
import android.content.Context;

import com.xiaoeyv.chargex.state.AppContainer;

/** 应用级容器入口：Service / Activity 都从这里拿同一组实例，不再依赖静态全局状态。 */
public final class ChargeXApp extends Application {

    private AppContainer container;

    @Override
    public void onCreate() {
        super.onCreate();
        container = new AppContainer(this);
    }

    public AppContainer container() {
        return container;
    }

    public static ChargeXApp from(Context ctx) {
        return (ChargeXApp) ctx.getApplicationContext();
    }
}
