// Copyright (C) 2026 Gitucc
// SPDX-License-Identifier: GPL-3.0-or-later

package io.github.gitucc.NotyIsFolded.hook;

import android.annotation.SuppressLint;
import android.content.Context;
import android.os.Bundle;
import android.os.UserHandle;
import android.service.notification.StatusBarNotification;

import io.github.gitucc.NotyIsFolded.bridge.Wire;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Collection;

@SuppressLint("PrivateApi")
final class HyperOsFoldBindings {
    private static final String COLLECTION = Wire.SYSTEM_UI + ".statusbar.notification.collection.";

    final Method attach;
    final Method dispatch;
    final Method setFold;
    private final Method allNotifications;
    private final Method markFold;
    private final Method invalidate;
    private final Method suppressFold;
    private final Method isEntrance;
    private final Method readLegacyFold;
    private final Field sbnField;
    private final Field isFolded;
    private final Field contextField;
    private final FoldEntranceRefresh refreshEntrance;

    HyperOsFoldBindings(ClassLoader loader) throws ReflectiveOperationException {
        Class<?> coordinatorClass = loader.loadClass(COLLECTION + "coordinator.FoldCoordinator");
        Class<?> pipelineClass = loader.loadClass(COLLECTION + "NotifPipeline");
        Class<?> collectionClass = loader.loadClass(COLLECTION + "NotifCollection");
        Class<?> entryClass = loader.loadClass(COLLECTION + "NotificationEntry");
        String notification = Wire.SYSTEM_UI + ".statusbar.notification.";
        Class<?> expandedClass = loader.loadClass(notification + "ExpandedNotification");
        // SystemUI variants expose fold state either as mIsFold or through NotificationUtil.isFold.
        isFolded = fieldIfPresent(expandedClass, "mIsFold");
        boolean legacyFold = isFolded == null;
        Class<?> util = loader.loadClass(notification + (legacyFold ? "NotificationUtil" : "utils.NotificationUtil"));
        Class<?> miuiUtil = legacyFold ? util : loader.loadClass("com.miui.systemui.notification.MiuiBaseNotifUtil");
        attach = method(coordinatorClass, "attach", pipelineClass);
        dispatch = method(collectionClass, "dispatchEvents");
        setFold = method(util, "setFold", entryClass, boolean.class);
        allNotifications = method(pipelineClass, "getAllNotifs");
        markFold = methodIfPresent(coordinatorClass, "markEntryInfoWhenConfigChanged", entryClass, boolean.class);
        invalidate = method(coordinatorClass, "invalidateListWithFold", String.class);
        suppressFold = method(miuiUtil, "shouldSuppressFold");
        isEntrance = methodIfPresent(miuiUtil, "isFoldEntrance", legacyFold ? expandedClass : StatusBarNotification.class);
        readLegacyFold = legacyFold ? method(util, "isFold", expandedClass) : null;
        sbnField = field(entryClass, "mSbn");
        contextField = field(coordinatorClass, "context");
        refreshEntrance = bindEntranceRefresh(loader, coordinatorClass, legacyFold);
    }

    Collection<?> allNotifications(Object pipeline) throws ReflectiveOperationException {
        return (Collection<?>) allNotifications.invoke(pipeline);
    }

    StatusBarNotification sbn(Object entry) throws IllegalAccessException {
        return (StatusBarNotification) sbnField.get(entry);
    }

    Context context(Object coordinator) throws IllegalAccessException {
        return (Context) contextField.get(coordinator);
    }

    boolean readFold(StatusBarNotification item) throws ReflectiveOperationException {
        return readLegacyFold == null
                ? isFolded.getBoolean(item)
                : (boolean) readLegacyFold.invoke(null, item);
    }

    void writeFold(Object coordinator, Object entry, boolean folded, boolean updateMenu)
            throws ReflectiveOperationException {
        if (updateMenu && markFold != null) markFold.invoke(coordinator, entry, folded);
        else setFold.invoke(null, entry, folded);
    }

    boolean isFoldEntrance(StatusBarNotification item) throws ReflectiveOperationException {
        if (isEntrance != null) return (boolean) isEntrance.invoke(null, item);
        Bundle extras = item.getNotification().extras;
        return extras != null && extras.getBoolean("miui_unimportant");
    }

    boolean shouldSuppressFold() throws ReflectiveOperationException {
        return (boolean) suppressFold.invoke(null);
    }

    void refreshDisplay(Object coordinator) throws ReflectiveOperationException {
        invalidate.invoke(coordinator, "NotyIsFolded");
        refreshEntrance.update(coordinator);
    }

    private static FoldEntranceRefresh bindEntranceRefresh(ClassLoader loader, Class<?> coordinatorClass, boolean legacyFold)
            throws ReflectiveOperationException {
        Field managerField = field(coordinatorClass, "foldManager");
        // SystemUI variants refresh the entrance through a debounce bridge or an entrance controller.
        Method debounce = methodIfPresent(coordinatorClass, "access$deBounceCheckFoldEntrance", coordinatorClass);
        Class<?> manager = managerField.getType();
        if (debounce != null || manager.isInterface()) {
            manager = loader.loadClass(Wire.SYSTEM_UI + ".statusbar.notification.history.FoldNotifManagerImpl");
        }
        Field showingFold = field(manager, legacyFold ? "isShowingUnimportant" : "isShowingFold");
        Method shouldShow = method(coordinatorClass, "shouldShow");
        if (debounce != null) {
            Method backToShade = method(manager, "back2Shade", boolean.class);
            return owner -> {
                debounce.invoke(null, owner);
                Object foldManager = managerField.get(owner);
                if (showingFold.getBoolean(foldManager) && !(boolean) shouldShow.invoke(owner)) {
                    backToShade.invoke(foldManager, true);
                }
            };
        }

        Field controller = field(coordinatorClass, "foldEntranceController");
        Field userTracker = field(coordinatorClass, "userTracker");
        Method checkEntrance = method(controller.getType(), "checkFoldEntrance", boolean.class, UserHandle.class);
        Method activeUser = method(loader.loadClass(Wire.SYSTEM_UI + ".settings.UserTrackerImpl"), "getUserHandle");
        Method setShowingFold = method(manager, legacyFold ? "setShowingUnimportant" : "setShowingFold", boolean.class);
        return owner -> {
            boolean show = (boolean) shouldShow.invoke(owner);
            Object foldManager = managerField.get(owner);
            if (!show && showingFold.getBoolean(foldManager)) setShowingFold.invoke(foldManager, false);
            checkEntrance.invoke(controller.get(owner), show, activeUser.invoke(userTracker.get(owner)));
        };
    }

    private static Method method(Class<?> owner, String name, Class<?>... parameters)
            throws NoSuchMethodException {
        Method method = owner.getDeclaredMethod(name, parameters);
        method.setAccessible(true);
        return method;
    }

    private static Method methodIfPresent(Class<?> owner, String name, Class<?>... parameters) {
        try {
            return method(owner, name, parameters);
        } catch (NoSuchMethodException ignored) {
            return null;
        }
    }

    private static Field field(Class<?> owner, String name) throws NoSuchFieldException {
        Field field = owner.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    private static Field fieldIfPresent(Class<?> owner, String name) {
        try {
            return field(owner, name);
        } catch (NoSuchFieldException ignored) {
            return null;
        }
    }

    @FunctionalInterface
    private interface FoldEntranceRefresh {
        void update(Object coordinator) throws ReflectiveOperationException;
    }
}
