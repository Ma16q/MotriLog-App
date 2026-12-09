package com.motrilog.app.util;

import android.os.Handler;
import android.os.Looper;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Background threads for the app. Database work runs on one background thread so the
 * screen never freezes; results are posted back to the main (UI) thread.
 * Using a single thread also keeps database operations in the order they were requested.
 */
public final class AppExecutors {

    private static final ExecutorService DB = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "motrilog-db");
        t.setDaemon(true);
        return t;
    });
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private AppExecutors() {
    }

    /** Runs work on the database thread. */
    public static void db(Runnable work) {
        DB.execute(work);
    }

    /** Runs work on the database thread, then gives the result to onResult on the UI thread. */
    public static <T> void load(Supplier<T> work, Consumer<T> onResult) {
        DB.execute(() -> {
            T result = work.get();
            MAIN.post(() -> onResult.accept(result));
        });
    }

    public static void main(Runnable work) {
        MAIN.post(work);
    }
}
