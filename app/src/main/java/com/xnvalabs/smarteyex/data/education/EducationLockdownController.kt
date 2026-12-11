package com.xnvalabs.smarteyex.data.education

import android.app.Activity
import android.app.ActivityManager
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context

/**
 * Enforces Education Mode kiosk lockdown only on a device provisioned as Device Owner.
 * A successful API call is not treated as proof: LOCK_TASK_MODE_LOCKED must be observable.
 */
object EducationLockdownController {
    enum class Result { ENFORCED, NOT_DEVICE_OWNER, DISABLED }

    fun apply(activity: Activity, enabled: Boolean): Result {
        val manager = activity.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        if (!manager.isDeviceOwnerApp(activity.packageName)) {
            return if (enabled) Result.NOT_DEVICE_OWNER else Result.DISABLED
        }

        val admin = ComponentName(activity, EducationDeviceAdminReceiver::class.java)
        val activityManager = activity.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        return runCatching {
            if (enabled) {
                manager.setLockTaskPackages(admin, arrayOf(activity.packageName))
                manager.setLockTaskFeatures(admin, DevicePolicyManager.LOCK_TASK_FEATURE_NONE)
                if (activityManager.lockTaskModeState != ActivityManager.LOCK_TASK_MODE_LOCKED) {
                    activity.startLockTask()
                }
                if (activityManager.lockTaskModeState != ActivityManager.LOCK_TASK_MODE_LOCKED) {
                    // Do not report a mere screen-pinning state as administrative lockdown.
                    if (activityManager.lockTaskModeState == ActivityManager.LOCK_TASK_MODE_PINNED) {
                        activity.stopLockTask()
                    }
                    Result.NOT_DEVICE_OWNER
                } else {
                    Result.ENFORCED
                }
            } else {
                if (activityManager.lockTaskModeState != ActivityManager.LOCK_TASK_MODE_NONE) {
                    activity.stopLockTask()
                }
                manager.setLockTaskPackages(admin, emptyArray())
                Result.DISABLED
            }
        }.getOrElse {
            if (enabled) Result.NOT_DEVICE_OWNER else Result.DISABLED
        }
    }

    fun isDeviceOwner(context: Context): Boolean =
        (context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager)
            .isDeviceOwnerApp(context.packageName)
}
