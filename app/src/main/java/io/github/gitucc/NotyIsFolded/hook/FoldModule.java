// Copyright (C) 2026 Gitucc
// SPDX-License-Identifier: GPL-3.0-or-later

package io.github.gitucc.NotyIsFolded.hook;

import android.annotation.SuppressLint;
import android.app.Application;
import android.util.Log;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

import io.github.gitucc.NotyIsFolded.BuildConfig;
import io.github.gitucc.NotyIsFolded.bridge.Wire;
import io.github.libxposed.api.XposedModule;

public final class FoldModule extends XposedModule {
    static final String TAG = "NotyIsFolded";
    private SystemUiRuntime runtime;

    @Override
    public void onPackageReady(PackageReadyParam param) {
        if (param.isFirstPackage() && Wire.SYSTEM_UI.equals(param.getPackageName())) {
            install(param.getClassLoader(), null, List.of());
        }
    }

    @Override
    public boolean onHotReloading(HotReloadingParam param) {
        if (runtime == null) return true;
        try {
            param.setSavedInstanceState(runtime.retire());
            runtime = null;
            return true;
        } catch (Exception e) {
            log(Log.ERROR, TAG, "Unable to retire SystemUI hooks", e);
            return false;
        }
    }

    @Override
    public void onHotReloaded(HotReloadedParam param) {
        Object[] saved = (Object[]) param.getSavedInstanceState();
        ClassLoader loader = saved == null ? hostLoader() : (ClassLoader) saved[0];
        if (loader != null) install(loader, saved, param.getOldHookHandles());
    }

    @SuppressLint({"PrivateApi", "DiscouragedPrivateApi"})
    private ClassLoader hostLoader() {
        try {
            Method current = Class.forName("android.app.ActivityThread").getDeclaredMethod("currentApplication");
            current.setAccessible(true);
            Application app = (Application) current.invoke(null);
            return app == null ? null : app.getClassLoader();
        } catch (ReflectiveOperationException e) {
            log(Log.ERROR, TAG, "Unable to obtain SystemUI classloader", e);
            return null;
        }
    }

    private void install(ClassLoader loader, Object[] saved, List<HookHandle> oldHooks) {
        List<HookHandle> obsolete = new ArrayList<>(oldHooks);
        try {
            SystemUiRuntime next = new SystemUiRuntime(loader, getRemotePreferences(Wire.SETTINGS), saved);
            bind(next.hooks.attach, "fold-attach", chain -> {
                Object result = chain.proceed();
                next.onAttached(chain.getThisObject(), chain.getArg(0));
                return result;
            }, obsolete);
            bind(next.hooks.dispatch, "fold-dispatch", chain -> {
                next.beforeDispatch();
                try {
                    return chain.proceed();
                } finally {
                    next.afterDispatch();
                }
            }, obsolete);
            bind(next.hooks.setFold, "fold-set", chain -> {
                Object entry = chain.getArg(0);
                boolean nativeFold = (Boolean) chain.getArg(1);
                boolean effective = next.nativeFoldChanged(entry, nativeFold);
                return effective == nativeFold ? chain.proceed()
                        : chain.proceed(new Object[]{entry, effective});
            }, obsolete);
            for (HookHandle obsoleteHook : obsolete) obsoleteHook.unhook();
            runtime = next;
            next.start();
            log(Log.INFO, TAG, "SystemUI hooks ready, build " + BuildConfig.VERSION_CODE);
        } catch (ReflectiveOperationException | RuntimeException e) {
            log(Log.ERROR, TAG, "Cannot initialize SystemUI", e);
        }
    }

    private void bind(Method method, String id, Hooker callback, List<HookHandle> obsolete) {
        for (int index = 0; index < obsolete.size(); index++) {
            HookHandle old = obsolete.get(index);
            if (method.equals(old.getExecutable()) && id.equals(old.getId())) {
                old.replaceHook(callback);
                obsolete.remove(index);
                return;
            }
        }
        hook(method).setId(id).setExceptionMode(ExceptionMode.PROTECTIVE).intercept(callback);
    }
}
