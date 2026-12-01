// Copyright (C) 2026 Gitucc
// SPDX-License-Identifier: GPL-3.0-or-later

package io.github.gitucc.NotyIsFolded.hook;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Process;
import android.util.Log;

import io.github.gitucc.NotyIsFolded.BuildConfig;
import io.github.gitucc.NotyIsFolded.bridge.Wire;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

final class CatalogResponder {
    private static final Uri RESULTS = Uri.parse("content://" + BuildConfig.APPLICATION_ID + ".results");

    private final Handler main;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final String session;
    private Future<?> activeCatalogTask;
    private Future<?> activeIconTask;
    private String lastRequest;
    private String lastIconRequest;
    private volatile boolean stopped;

    CatalogResponder(Handler main, SharedPreferences settings, String savedSession, String savedLastRequest) {
        this.main = main;
        this.session = savedSession == null ? UUID.randomUUID().toString() : savedSession;
        this.lastRequest = savedLastRequest;
        // Do not replay the icon request left in preferences when a responder is created.
        String storedIcons = settings.getString(Wire.ICON_REQUEST, null);
        if (storedIcons != null) {
            try {
                lastIconRequest = new JSONObject(storedIcons).optString(Wire.ID, null);
            } catch (Exception ignored) {
                // A malformed saved request does not prevent the responder from starting.
            }
        }
    }

    String session() {
        return session;
    }

    String lastRequest() {
        return lastRequest;
    }

    void handleRequest(Context context, SharedPreferences settings, Set<String> seen, Map<String, Long> lastPosts)
            throws Exception {
        String stored = settings.getString(Wire.REQUEST, null);
        if (stored == null) return;
        JSONObject request = new JSONObject(stored);
        String id = request.getString(Wire.ID);
        if (id.equals(lastRequest)) return;
        lastRequest = id;
        String operation = request.getString(Wire.OP);
        if (Wire.RESTART.equals(operation)) {
            if (session.equals(request.optString(Wire.SESSION))) {
                Bundle response = new Bundle();
                response.putString(Wire.ID, id);
                response.putString(Wire.OP, Wire.RESTART);
                submitCatalog(() -> {
                    if (publish(context, Wire.METHOD_RESULT, response)) {
                        main.postDelayed(() -> Process.killProcess(Process.myPid()), 250);
                    }
                });
            } else {
                submitCatalog(() -> publish(context, Wire.METHOD_HEARTBEAT, new Bundle()));
            }
            return;
        }
        String pkg = request.optString(Wire.PACKAGE);
        boolean includeHistory = Wire.APPS.equals(operation) || Wire.CHANNELS.equals(operation);
        // Give the worker stable snapshots while live notification history continues to change.
        Set<String> observed = includeHistory ? Set.copyOf(seen) : Set.of();
        Map<String, Long> recent = includeHistory ? Map.copyOf(lastPosts) : Map.of();
        submitCatalog(() -> {
            Bundle result;
            try {
                result = ChannelCatalog.read(context, operation, pkg, observed, recent);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            } catch (Exception e) {
                if (stopped || Thread.currentThread().isInterrupted()) return;
                Log.e(FoldModule.TAG, "Catalog request failed: " + operation, e);
                result = new Bundle();
                result.putString(Wire.ERROR, e.getClass().getSimpleName());
            }
            if (stopped || Thread.currentThread().isInterrupted()) return;
            result.putString(Wire.ID, id);
            result.putString(Wire.OP, operation);
            publish(context, Wire.METHOD_RESULT, result);
        });
    }

    void handleIconRequest(Context context, SharedPreferences settings) throws Exception {
        String stored = settings.getString(Wire.ICON_REQUEST, null);
        if (stored == null) return;
        JSONObject request = new JSONObject(stored);
        String id = request.getString(Wire.ID);
        if (id.equals(lastIconRequest)) return;
        lastIconRequest = id;
        JSONArray entries = request.getJSONArray(Wire.ENTRIES);
        ArrayList<String> names = new ArrayList<>();
        for (int index = 0; index < Math.min(entries.length(), Wire.ICON_BATCH_SIZE); index++) {
            names.add(entries.getString(index));
        }
        int size = request.getInt(Wire.ICON_SIZE);
        submitIcons(() -> {
            try {
                Bundle result = ChannelCatalog.icons(context, names, size);
                try {
                    if (!stopped && !Thread.currentThread().isInterrupted()) {
                        result.putString(Wire.ID, id);
                        publish(context, Wire.METHOD_ICONS, result);
                    }
                } finally {
                    ArrayList<Bundle> rows = result.getParcelableArrayList(Wire.ENTRIES, Bundle.class);
                    if (rows != null) {
                        for (Bundle row : rows) {
                            Bitmap icon = row.getParcelable(Wire.ICON, Bitmap.class);
                            if (icon != null) icon.recycle();
                        }
                    }
                }
            } catch (Exception e) {
                if (!stopped) Log.w(FoldModule.TAG, "Icon request failed", e);
            }
        });
    }

    void shutdown() throws InterruptedException {
        stopped = true;
        worker.shutdownNow();
        if (!worker.awaitTermination(3, TimeUnit.SECONDS)) {
            throw new IllegalStateException("Catalog task is still running");
        }
    }

    private void submitCatalog(Runnable work) {
        if (stopped) return;
        if (activeCatalogTask != null) activeCatalogTask.cancel(true);
        if (activeIconTask != null) activeIconTask.cancel(true);
        activeCatalogTask = worker.submit(work);
    }

    private void submitIcons(Runnable work) {
        if (stopped) return;
        if (activeIconTask != null) activeIconTask.cancel(true);
        activeIconTask = worker.submit(work);
    }

    private boolean publish(Context context, String method, Bundle data) {
        if (stopped || context == null) return false;
        data.putString(Wire.SESSION, session);
        try {
            return context.getContentResolver().call(RESULTS, method, null, data) != null;
        } catch (RuntimeException e) {
            Log.w(FoldModule.TAG, "Cannot reach settings: " + method, e);
            return false;
        }
    }
}
