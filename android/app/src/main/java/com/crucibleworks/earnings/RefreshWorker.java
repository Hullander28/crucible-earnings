package com.crucibleworks.earnings;

import android.content.Context;
import androidx.annotation.NonNull;
import androidx.work.*;
import java.util.concurrent.TimeUnit;

public class RefreshWorker extends Worker {
    public RefreshWorker(@NonNull Context c, @NonNull WorkerParameters p) { super(c, p); }

    @NonNull @Override public Result doWork() {
        Context c = getApplicationContext();
        try {
            Api.fetch(c, getInputData().getBoolean("force", false));
        } catch (Exception e) {
            Api.noteError(c, e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage());
            EarningsWidget.updateAll(c);
            return getRunAttemptCount() < 3 ? Result.retry() : Result.failure();
        }
        EarningsWidget.updateAll(c);
        MainActivity.notifyData(c);
        return Result.success();
    }

    static void schedule(Context c) {
        PeriodicWorkRequest req = new PeriodicWorkRequest.Builder(RefreshWorker.class, 30, TimeUnit.MINUTES)
            .setConstraints(new Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build();
        WorkManager.getInstance(c).enqueueUniquePeriodicWork("earnings-refresh", ExistingPeriodicWorkPolicy.KEEP, req);
    }

    static void cancel(Context c) {
        WorkManager.getInstance(c).cancelUniqueWork("earnings-refresh");
    }

    static void refreshNow(Context c, boolean force) {
        OneTimeWorkRequest req = new OneTimeWorkRequest.Builder(RefreshWorker.class)
            .setInputData(new Data.Builder().putBoolean("force", force).build())
            .setConstraints(new Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build();
        WorkManager.getInstance(c).enqueueUniqueWork("earnings-refresh-now", ExistingWorkPolicy.REPLACE, req);
    }
}
