package com.xiaoeyv.chargex.widget;

import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.os.Bundle;

/** 桌面小组件入口：从持久化快照恢复，点击由 RemoteViews 打开 App。 */
public final class ChargeWidgetProvider extends AppWidgetProvider {

    @Override
    public void onUpdate(Context context, AppWidgetManager appWidgetManager, int[] appWidgetIds) {
        ChargeWidgetUpdater.updateAll(context);
    }

    @Override
    public void onEnabled(Context context) {
        ChargeWidgetUpdater.updateAll(context);
    }

    @Override
    public void onAppWidgetOptionsChanged(Context context, AppWidgetManager manager,
                                          int appWidgetId, Bundle newOptions) {
        ChargeWidgetUpdater.updateWidget(context, manager, appWidgetId);
    }
}
