package com.xiaoeyv.chargex.export;

import android.content.Context;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;

import com.xiaoeyv.chargex.CsvExporter;
import com.xiaoeyv.chargex.state.ChargeRepository;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** CSV 导出的后台边界：快照、格式化与写盘都不占用主线程。 */
public final class CsvExportCoordinator {

    public interface Callback {
        void onSuccess(String message);

        void onError(Exception e);
    }

    private final ChargeRepository repository;
    private final ExecutorService io = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "csv-export");
        t.setDaemon(true);
        return t;
    });
    private final Handler main = new Handler(Looper.getMainLooper());

    public CsvExportCoordinator(ChargeRepository repository) {
        this.repository = repository;
    }

    public void exportToDownloads(Context ctx, Callback cb) {
        io.execute(() -> {
            try {
                requireData();
                String path = CsvExporter.exportToDownloads(ctx, repository.ring().snapshot());
                success("已导出到 " + path, cb);
            } catch (Exception e) {
                failure(e, cb);
            }
        });
    }

    public void exportToUri(Context ctx, Uri uri, Callback cb) {
        io.execute(() -> {
            try {
                requireData();
                CsvExporter.write(ctx, uri, repository.ring().snapshot());
                success("已导出", cb);
            } catch (Exception e) {
                failure(e, cb);
            }
        });
    }

    public void shutdown() {
        io.shutdownNow();
    }

    private void requireData() {
        if (repository.ring().isEmpty()) throw new IllegalStateException("还没有采样数据");
    }

    private void success(String message, Callback cb) {
        if (cb != null) main.post(() -> cb.onSuccess(message));
    }

    private void failure(Exception e, Callback cb) {
        if (cb != null) main.post(() -> cb.onError(e));
    }
}
