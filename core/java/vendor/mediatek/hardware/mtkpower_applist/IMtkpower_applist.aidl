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

package vendor.mediatek.hardware.mtkpower_applist;

// Client-side subset of the stock OS3.0.305.0 V3 interface (the service also has the older
// notifyAppState, setSysInfo and getSysInfo; only explicit method ids 1..4 are stable, so
// declaring just the one we use keeps the transaction codes of the vendor service intact).
// Method id 1 is binder transaction 2 (checked against BpMtkpower_applist in the vendor
// vendor.mediatek.hardware.mtkpower_applist-V3-ndk.so and by calling it on the device).
/**
 * @hide
 */
interface IMtkpower_applist {
    oneway void notifyAppStateInfo(String packageName, String activityName, int pid,
            int activityId, int state, int uid) = 1;
}
