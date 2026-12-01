// Copyright (C) 2026 Gitucc
// SPDX-License-Identifier: GPL-3.0-or-later

package io.github.gitucc.NotyIsFolded.hook;

import android.annotation.SuppressLint;
import android.app.ActivityManager;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.os.Bundle;

import io.github.gitucc.NotyIsFolded.bridge.Wire;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class ChannelCatalog {
    private ChannelCatalog() {}

    static Bundle read(Context context, String operation, String pkg,
                       Set<String> seen, Map<String, Long> lastPosts) throws Exception {
        PackageManager packages = context.getPackageManager();
        Reader reader = new Reader();
        Bundle result = new Bundle();
        ArrayList<String> observed = new ArrayList<>();
        Bundle recent = new Bundle();
        switch (operation) {
            case Wire.APPS -> result.putParcelableArrayList(
                    Wire.ENTRIES, readApps(packages, reader, seen, lastPosts, observed, recent));
            case Wire.CHANNELS -> result.putParcelableArrayList(
                    Wire.ENTRIES, readChannels(packages, reader, pkg, seen, lastPosts, observed, recent));
            case Wire.MINIMUM -> result.putStringArrayList(Wire.ENTRIES, readMinimum(packages, reader));
            default -> throw new IllegalArgumentException(operation);
        }
        if (!observed.isEmpty()) result.putStringArrayList(Wire.OBSERVED_CHANNELS, observed);
        if (!recent.isEmpty()) result.putBundle(Wire.LAST_POSTS, recent);
        return result;
    }

    // Package queries run in SystemUI, not in the settings app.
    @SuppressLint("QueryPermissionsNeeded")
    private static ArrayList<Bundle> readApps(
            PackageManager packages,
            Reader reader,
            Set<String> seen,
            Map<String, Long> lastPosts,
            ArrayList<String> observed,
            Bundle recent) throws ReflectiveOperationException, InterruptedException {
        ArrayList<Bundle> rows = new ArrayList<>();
        int systemFlags = ApplicationInfo.FLAG_SYSTEM | ApplicationInfo.FLAG_UPDATED_SYSTEM_APP;
        for (PackageInfo info : packages.getInstalledPackages(0)) {
            if (Thread.currentThread().isInterrupted()) throw new InterruptedException();
            ApplicationInfo app = info.applicationInfo;
            if (app == null) continue;
            Bundle row = new Bundle();
            row.putString(Wire.PACKAGE, app.packageName);
            row.putString(Wire.NAME, app.loadLabel(packages).toString());
            ArrayList<String> channelIds = new ArrayList<>();
            for (Object entry : reader.channels(app.packageName, app.uid)) {
                NotificationChannel channel = (NotificationChannel) entry;
                channelIds.add(channel.getId());
                String key = key(app.packageName, channel);
                if (seen.contains(key)) observed.add(key);
            }
            row.putStringArrayList(Wire.REGISTERED_CHANNELS, channelIds);
            row.putBoolean(Wire.SYSTEM_APP, (app.flags & systemFlags) != 0);
            row.putLong(Wire.FIRST_INSTALL, info.firstInstallTime);
            row.putLong(Wire.LAST_UPDATE, info.lastUpdateTime);
            addLastPost(lastPosts, recent, app.packageName);
            rows.add(row);
        }
        return rows;
    }

    private static ArrayList<Bundle> readChannels(
            PackageManager packages,
            Reader reader,
            String pkg,
            Set<String> seen,
            Map<String, Long> lastPosts,
            ArrayList<String> observed,
            Bundle recent) throws ReflectiveOperationException, PackageManager.NameNotFoundException {
        ArrayList<Bundle> rows = new ArrayList<>();
        for (Object entry : reader.channels(pkg, packages.getPackageUid(pkg, 0))) {
            NotificationChannel channel = (NotificationChannel) entry;
            Bundle row = new Bundle();
            row.putString(Wire.ID, channel.getId());
            CharSequence name = channel.getName();
            row.putString(Wire.NAME, name == null || name.length() == 0 ? channel.getId() : name.toString());
            row.putInt(Wire.IMPORTANCE, channel.getImportance());
            String key = key(pkg, channel);
            row.putString(Wire.KEY, key);
            if (seen.contains(key)) observed.add(key);
            rows.add(row);
        }
        addLastPost(lastPosts, recent, pkg);
        return rows;
    }

    // Package queries run in SystemUI, not in the settings app.
    @SuppressLint("QueryPermissionsNeeded")
    private static ArrayList<String> readMinimum(PackageManager packages, Reader reader)
            throws ReflectiveOperationException, InterruptedException {
        ArrayList<String> keys = new ArrayList<>();
        for (ApplicationInfo app : packages.getInstalledApplications(0)) {
            if (Thread.currentThread().isInterrupted()) throw new InterruptedException();
            for (Object entry : reader.channels(app.packageName, app.uid)) {
                NotificationChannel channel = (NotificationChannel) entry;
                if (channel.getImportance() == NotificationManager.IMPORTANCE_MIN) {
                    keys.add(key(app.packageName, channel));
                }
            }
        }
        return keys;
    }

    private static void addLastPost(Map<String, Long> lastPosts, Bundle recent, String pkg) {
        Long time = lastPosts.get(pkg);
        if (time != null) recent.putLong(pkg, time);
    }

    static Bundle icons(Context context, List<String> names, int requestedSize) {
        PackageManager packages = context.getPackageManager();
        ActivityManager activity = context.getSystemService(ActivityManager.class);
        int size = activity == null ? requestedSize : Math.min(requestedSize, activity.getLauncherLargeIconSize());
        ArrayList<Bundle> icons = new ArrayList<>();
        for (String name : names) {
            if (Thread.currentThread().isInterrupted()) break;
            Bundle row = new Bundle();
            row.putString(Wire.PACKAGE, name);
            try {
                ApplicationInfo app = packages.getApplicationInfo(name, 0);
                if (size > 0 && app.icon != 0) {
                    Drawable icon = app.loadIcon(packages);
                    Bitmap bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
                    try {
                        icon.setBounds(0, 0, size, size);
                        icon.draw(new Canvas(bitmap));
                        Bitmap shared = bitmap.asShared();
                        if (shared != bitmap) bitmap.recycle();
                        row.putParcelable(Wire.ICON, shared);
                    } catch (RuntimeException e) {
                        if (!bitmap.isRecycled()) bitmap.recycle();
                        throw e;
                    }
                }
            } catch (PackageManager.NameNotFoundException | RuntimeException ignored) {
                // The app list supplies a default icon when an icon cannot be loaded.
            }
            icons.add(row);
        }
        Bundle result = new Bundle();
        result.putParcelableArrayList(Wire.ENTRIES, icons);
        return result;
    }

    private static String key(String pkg, NotificationChannel channel) {
        return Wire.channelKey(0, pkg, channel.getId());
    }

    private static final class Reader {
        private final Object service;
        private final Method getChannels;
        private final Method getList;

        @SuppressLint({"PrivateApi", "DiscouragedPrivateApi"})
        Reader() throws ReflectiveOperationException {
            Method getService = NotificationManager.class.getDeclaredMethod("getService");
            getService.setAccessible(true);
            service = getService.invoke(null);
            getChannels = Class.forName("android.app.INotificationManager")
                    .getMethod("getNotificationChannelsForPackage", String.class, int.class, boolean.class);
            getList = getChannels.getReturnType().getMethod("getList");
        }

        List<?> channels(String pkg, int uid) throws ReflectiveOperationException {
            Object slice = getChannels.invoke(service, pkg, uid, false);
            if (slice == null) return List.of();
            List<?> list = (List<?>) getList.invoke(slice);
            return list == null ? List.of() : list;
        }
    }
}
