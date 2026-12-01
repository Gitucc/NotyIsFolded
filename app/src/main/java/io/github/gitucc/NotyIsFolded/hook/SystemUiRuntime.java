// Copyright (C) 2026 Gitucc
// SPDX-License-Identifier: GPL-3.0-or-later

package io.github.gitucc.NotyIsFolded.hook;

import android.app.Notification;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Process;
import android.service.notification.StatusBarNotification;
import android.util.Log;

import io.github.gitucc.NotyIsFolded.bridge.Wire;
import io.github.gitucc.NotyIsFolded.bridge.Wire.Rule;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

final class SystemUiRuntime {
    // Object[] slots are used across ClassLoader boundaries during hot reload.
    private static final int SAVED_LOADER = 0;
    private static final int SAVED_COORDINATOR = 1;
    private static final int SAVED_PIPELINE = 2;
    private static final int SAVED_SESSION = 3;
    private static final int SAVED_LAST_REQUEST = 4;
    private static final int SAVED_SNAPSHOTS = 5;
    private static final int SAVED_HISTORY = 6;

    final HyperOsFoldBindings hooks;
    private final ClassLoader loader;
    private final SharedPreferences settings;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final CatalogResponder responder;
    // Preserve native values separately from overrides; check the SBN identity before reusing a snapshot.
    private final IdentityHashMap<Object, NativeFold> applied = new IdentityHashMap<>();
    private final Set<String> seen = new HashSet<>();
    private final Map<String, Long> lastPosts = new HashMap<>();
    private final SharedPreferences.OnSharedPreferenceChangeListener listener =
            (prefs, key) -> main.post(() -> onPreferencesChanged(key));
    private final Runnable updateDisplay = this::refreshDisplay;

    private Object coordinator;
    private Object pipeline;
    private Context context;
    private Map<String, Rule> rules = Map.of();
    private int dispatchDepth;
    private boolean moduleWrite;
    private volatile boolean retired;

    SystemUiRuntime(ClassLoader loader, SharedPreferences settings, Object[] saved)
            throws ReflectiveOperationException {
        this.loader = loader;
        this.settings = settings;
        hooks = new HyperOsFoldBindings(loader);
        String savedSession = saved == null ? null : (String) saved[SAVED_SESSION];
        String savedLastRequest = saved == null ? null : (String) saved[SAVED_LAST_REQUEST];
        responder = new CatalogResponder(main, settings, savedSession, savedLastRequest);
        if (saved != null) {
            coordinator = saved[SAVED_COORDINATOR];
            pipeline = saved[SAVED_PIPELINE];
            if (coordinator != null) context = hooks.context(coordinator);
            for (Object[] record : (Object[][]) saved[SAVED_SNAPSHOTS]) {
                applied.put(record[0], new NativeFold((StatusBarNotification) record[1], (boolean) record[2]));
            }
            if (saved.length > SAVED_HISTORY) {
                Bundle history = (Bundle) saved[SAVED_HISTORY];
                seen.addAll(history.getStringArrayList(Wire.OBSERVED_CHANNELS));
                Bundle times = history.getBundle(Wire.LAST_POSTS);
                for (String pkg : times.keySet()) lastPosts.put(pkg, times.getLong(pkg));
            }
        }
    }

    void start() {
        settings.registerOnSharedPreferenceChangeListener(listener);
        main.post(() -> onPreferencesChanged(null));
    }

    void onAttached(Object coordinator, Object pipeline) throws IllegalAccessException {
        this.coordinator = coordinator;
        this.pipeline = pipeline;
        context = hooks.context(coordinator);
        main.post(() -> onPreferencesChanged(null));
    }

    private void onPreferencesChanged(String key) {
        if (retired) return;
        if (key == null || Wire.RULES.equals(key)) {
            try {
                rules = Wire.readRules(settings.getString(Wire.RULES, null));
                reconcile();
            } catch (Exception e) {
                Log.e(FoldModule.TAG, "Cannot apply fold rules", e);
            }
        }
        if (context == null) return;
        try {
            if (key == null || Wire.REQUEST.equals(key)) {
                responder.handleRequest(context, settings, seen, lastPosts);
            }
            if (key == null || Wire.ICON_REQUEST.equals(key)) {
                responder.handleIconRequest(context, settings);
            }
        } catch (Exception e) {
            Log.e(FoldModule.TAG, "Cannot handle catalog request", e);
        }
    }

    void beforeDispatch() {
        if (retired) return;
        // Restore tracked native values for the outermost dispatch; afterDispatch reapplies rules.
        if (dispatchDepth++ != 0) return;
        try {
            for (Map.Entry<Object, NativeFold> row : applied.entrySet()) {
                NativeFold state = row.getValue();
                if (hooks.sbn(row.getKey()) == state.sbn()) writeFold(row.getKey(), state.folded(), false);
            }
        } catch (ReflectiveOperationException e) {
            Log.e(FoldModule.TAG, "Cannot restore native state before dispatch", e);
        }
    }

    void afterDispatch() {
        if (retired || --dispatchDepth != 0) return;
        try {
            reconcile();
        } catch (ReflectiveOperationException e) {
            Log.e(FoldModule.TAG, "Cannot apply rules after dispatch", e);
        }
    }

    boolean nativeFoldChanged(Object entry, boolean folded) {
        if (retired || moduleWrite || !main.getLooper().isCurrentThread()) return folded;
        try {
            StatusBarNotification item = hooks.sbn(entry);
            Rule rule = ruleFor(item);
            if (rule == Rule.SYSTEM) {
                applied.remove(entry);
                return folded;
            }
            applied.put(entry, new NativeFold(item, folded));
            if (dispatchDepth != 0) return folded;
            boolean effective = Wire.effectiveFold(folded, rule);
            if (effective != folded) scheduleRefresh();
            return effective;
        } catch (ReflectiveOperationException e) {
            Log.e(FoldModule.TAG, "Cannot track native fold", e);
            return folded;
        }
    }

    private void reconcile() throws ReflectiveOperationException {
        if (pipeline == null) return;
        Collection<?> entries = hooks.allNotifications(pipeline);
        applied.keySet().retainAll(entries);
        boolean changed = false;
        for (Object entry : entries) {
            StatusBarNotification item = hooks.sbn(entry);
            if (item == null) continue;
            String key = channelKey(item);
            if (key != null && !hooks.isFoldEntrance(item)) {
                seen.add(key);
                String pkg = item.getPackageName();
                long time = item.getPostTime();
                if (time > lastPosts.getOrDefault(pkg, 0L)) lastPosts.put(pkg, time);
            }
            NativeFold previous = applied.get(entry);
            boolean currentFold = hooks.readFold(item);
            boolean nativeFold = previous != null && previous.sbn() == item ? previous.folded() : currentFold;
            Rule rule = ruleFor(item);
            if (rule == Rule.SYSTEM) applied.remove(entry);
            else applied.put(entry, new NativeFold(item, nativeFold));
            boolean desired = Wire.effectiveFold(nativeFold, rule);
            if (currentFold != desired) {
                writeFold(entry, desired, true);
                changed = true;
            }
        }
        if (changed) scheduleRefresh();
    }

    private Rule ruleFor(StatusBarNotification item) throws ReflectiveOperationException {
        String key = channelKey(item);
        if (key == null) return Rule.SYSTEM;
        Rule rule = rules.getOrDefault(key, Rule.SYSTEM);
        if (rule == Rule.SYSTEM || (item.getNotification().flags & Notification.FLAG_GROUP_SUMMARY) != 0
                || hooks.isFoldEntrance(item) || hooks.shouldSuppressFold()) {
            return Rule.SYSTEM;
        }
        return rule;
    }

    private static String channelKey(StatusBarNotification item) {
        if (item == null || !Process.myUserHandle().equals(item.getUser())) return null;
        Notification notification = item.getNotification();
        if (notification.getChannelId() == null) return null;
        // Both sides encode the current user's channels with user segment 0.
        return Wire.channelKey(0, item.getPackageName(), notification.getChannelId());
    }

    private void writeFold(Object entry, boolean folded, boolean updateMenu)
            throws ReflectiveOperationException {
        moduleWrite = true;
        try {
            hooks.writeFold(coordinator, entry, folded, updateMenu);
        } finally {
            moduleWrite = false;
        }
    }

    private void scheduleRefresh() {
        main.removeCallbacks(updateDisplay);
        main.post(updateDisplay);
    }

    private void refreshDisplay() {
        if (retired || coordinator == null) return;
        try {
            hooks.refreshDisplay(coordinator);
        } catch (ReflectiveOperationException e) {
            Log.e(FoldModule.TAG, "Cannot refresh More notifications", e);
        }
    }

    Object[] retire() throws Exception {
        FutureTask<Object[]> takeState = new FutureTask<>(() -> {
            retired = true;
            settings.unregisterOnSharedPreferenceChangeListener(listener);
            main.removeCallbacksAndMessages(null);
            Object[][] snapshots = new Object[applied.size()][];
            int index = 0;
            for (Map.Entry<Object, NativeFold> row : applied.entrySet()) {
                snapshots[index++] = new Object[]{row.getKey(), row.getValue().sbn(), row.getValue().folded()};
            }
            Bundle history = new Bundle();
            history.putStringArrayList(Wire.OBSERVED_CHANNELS, new ArrayList<>(seen));
            Bundle times = new Bundle();
            lastPosts.forEach(times::putLong);
            history.putBundle(Wire.LAST_POSTS, times);
            return new Object[]{
                    loader, coordinator, pipeline, responder.session(), responder.lastRequest(), snapshots, history
            };
        });
        if (main.getLooper().isCurrentThread()) takeState.run();
        else main.post(takeState);
        Object[] snapshot = takeState.get(3, TimeUnit.SECONDS);
        responder.shutdown();
        return snapshot;
    }

    private record NativeFold(StatusBarNotification sbn, boolean folded) {}
}
