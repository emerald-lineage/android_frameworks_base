/*
 * Copyright (C) 2027 The LineageOS Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.android.server.wm;

import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.Process;
import android.os.RemoteException;
import android.os.ServiceManager;
import android.util.Slog;

import java.util.HashMap;
import java.util.Map;

import vendor.mediatek.hardware.mtkpower_applist.IMtkpower_applist;

/**
 * Sends the resumed activity state to the vendor MTK applist HAL
 * (vendor.mediatek.hardware.mtkpower_applist-service.mediatek). The service matches foreground
 * apps against /vendor/etc/power_app_cfg.xml and applies the listed power hints (launch boosts,
 * FPSGO/thermal/network settings). Stock HyperOS does the same from the framework; without a
 * client the stock service runs but never sees a foreground app.
 *
 * The WM lock is held when this is called, so the activity is snapshotted there and the binder
 * calls run on a background thread. On leave-resumed the values captured on resume are reused,
 * because the process may already be gone (getPid() == 0) by the time the activity is cleaned up.
 * State values are the service's: 0 PAUSED, 1 RESUMED, 2 unknown, 3 DEAD.
 */
final class MtkAppListNotifier {
    private static final String TAG = "MtkAppList";
    private static final String SERVICE_NAME =
            "vendor.mediatek.hardware.mtkpower_applist.IMtkpower_applist/default";

    private static final int STATE_PAUSED = 0;
    private static final int STATE_RESUMED = 1;
    private static final int STATE_DEAD = 3;

    private static final MtkAppListNotifier sInstance = new MtkAppListNotifier();

    private final Handler mHandler;
    // Worker thread only: activity key (identity hash of the ActivityRecord) -> last resume data.
    private final Map<Integer, AppState> mResumed = new HashMap<>();

    private IBinder mBinder;
    private IMtkpower_applist mService;

    private static final class AppState {
        final String packageName;
        final String activityName;
        final int pid;
        final int activityId;
        final int uid;

        AppState(String packageName, String activityName, int pid, int activityId, int uid) {
            this.packageName = packageName;
            this.activityName = activityName;
            this.pid = pid;
            this.activityId = activityId;
            this.uid = uid;
        }
    }

    static MtkAppListNotifier get() {
        return sInstance;
    }

    private MtkAppListNotifier() {
        final HandlerThread thread = new HandlerThread("MtkAppList",
                Process.THREAD_PRIORITY_BACKGROUND);
        thread.start();
        mHandler = new Handler(thread.getLooper());
    }

    // Called with the WM lock held.
    void onActivityResumed(ActivityRecord r) {
        final AppState state = snapshot(r);
        if (state == null) {
            return;
        }
        mHandler.post(() -> {
            mResumed.put(state.activityId, state);
            send(state, STATE_RESUMED);
        });
    }

    // Called with the WM lock held. Does not keep the ActivityRecord reference.
    void onActivityPaused(ActivityRecord r, boolean dead) {
        final AppState state = snapshot(r);
        if (state == null) {
            return;
        }
        final int appState = dead ? STATE_DEAD : STATE_PAUSED;
        mHandler.post(() -> {
            final AppState known = mResumed.remove(state.activityId);
            send(known != null ? known : state, appState);
        });
    }

    private static AppState snapshot(ActivityRecord r) {
        if (r == null || r.packageName == null || r.mActivityComponent == null) {
            return null;
        }
        return new AppState(r.packageName, r.mActivityComponent.getClassName(), r.getPid(),
                System.identityHashCode(r), r.getUid());
    }

    private void send(AppState state, int appState) {
        final IMtkpower_applist service = getService();
        if (service == null) {
            return;
        }
        try {
            service.notifyAppStateInfo(state.packageName, state.activityName, state.pid,
                    state.activityId, appState, state.uid);
        } catch (RemoteException | RuntimeException e) {
            Slog.w(TAG, "notifyAppStateInfo failed for " + state.packageName, e);
            mBinder = null;
            mService = null;
        }
    }

    private IMtkpower_applist getService() {
        final IBinder binder = ServiceManager.getService(SERVICE_NAME);
        if (binder == null) {
            return null;
        }
        if (binder != mBinder) {
            mBinder = binder;
            mService = IMtkpower_applist.Stub.asInterface(binder);
        }
        return mService;
    }
}
