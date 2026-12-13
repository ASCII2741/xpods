/*
    Xpods - your AirPods, fully featured on Android
    Copyright (C) 2026 ASCII2741 and Xpods contributors
    See THIRD_PARTY_NOTICES.md for the original 2026 notice.

    This program is free software: you can redistribute it and/or modify
    it under the terms of the GNU General Public License as published by
    the Free Software Foundation, either version 3 of the License, or
    any later version.

    This program is distributed in the hope that it will be useful,
    but WITHOUT ANY WARRANTY; without even the implied warranty of
    MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
    GNU General Public License for more details.

    You should have received a copy of the GNU General Public License
    along with this program.  If not, see <https://www.gnu.org/licenses/>.
*/

package io.github.ascii2741.xpods.health

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.health.connect.HealthConnectException
import android.health.connect.HealthConnectManager
import android.health.connect.InsertRecordsResponse
import android.health.connect.datatypes.Device
import android.health.connect.datatypes.ExerciseSessionRecord
import android.health.connect.datatypes.HeartRateRecord
import android.health.connect.datatypes.Metadata
import android.health.connect.datatypes.Record
import android.os.Build
import android.os.OutcomeReceiver
import android.os.ext.SdkExtensions
import android.util.Log
import androidx.annotation.RequiresApi
import kotlinx.coroutines.suspendCancellableCoroutine
import io.github.ascii2741.xpods.BuildConfig
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.coroutines.resume

/**
 * Writes AirPods measurements and workouts recorded in Xpods to Health Connect through the
 * platform API (android.health.connect, API 34+). No androidx.health dependency: on API 33 and in
 * builds with FEATURE_HEALTH_CONNECT off every call reports "not available" and writes nothing.
 *
 * Privacy: only write permissions are requested, nothing is read back, and nothing here logs
 * bpm values, record contents or exception messages (only the exception class).
 */
object HealthConnectGateway {
    private const val TAG = "HealthConnectGateway"

    private const val WRITE_HEART_RATE = "android.permission.health.WRITE_HEART_RATE"
    private const val WRITE_EXERCISE = "android.permission.health.WRITE_EXERCISE"

    /** Health Connect's accepted range for HeartRateSample (HeartRateRecord.java, 1..300). */
    private const val MIN_BPM = 1
    private const val MAX_BPM = 300

    /** Both write permissions; requested together. A fresh copy on every read. */
    val PERMISSIONS: Array<String>
        get() = arrayOf(WRITE_HEART_RATE, WRITE_EXERCISE)

    fun isAvailable(context: Context): Boolean =
        BuildConfig.FEATURE_HEALTH_CONNECT &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
            Api34.manager(context) != null

    fun hasPermissions(context: Context): Boolean = PERMISSIONS.all { granted(context, it) }

    /**
     * Inserts [batch] as one HeartRateRecord. Returns true when Health Connect accepted it;
     * false when Health Connect is unavailable, the heart-rate permission is missing, the batch
     * has no valid sample, or the insert failed. Re-sending the same batch updates the record
     * (the client record id is derived from its start time) instead of duplicating it.
     */
    suspend fun writeHeartRate(context: Context, batch: HeartRateBatch, deviceModel: String): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return false
        if (!isAvailable(context) || !granted(context, WRITE_HEART_RATE)) return false
        return Api34.writeHeartRate(context, batch, deviceModel)
    }

    /**
     * Inserts one ExerciseSessionRecord for a workout recorded in Xpods, spanning
     * [startMillis] to [endMillis] (wall-clock time, pauses included). [exerciseType] is an
     * android.health.connect.datatypes.ExerciseSessionType constant. Returns true when Health
     * Connect accepted it; false when Health Connect is unavailable, the exercise permission is
     * missing, the end is not after the start, or the insert failed. The client record id is
     * derived from the start time, so saving the same workout again updates its record instead
     * of adding a second one. The heart rate of the workout goes through [writeHeartRate].
     */
    suspend fun writeWorkout(
        context: Context,
        startMillis: Long,
        endMillis: Long,
        exerciseType: Int,
        title: String,
        deviceModel: String
    ): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return false
        if (!isAvailable(context) || !granted(context, WRITE_EXERCISE)) return false
        return Api34.writeWorkout(context, startMillis, endMillis, exerciseType, title, deviceModel)
    }

    /**
     * Opens Health Connect's permission screen for Xpods, where access can still be allowed
     * after Health Connect stopped showing its request (it does after repeated refusals). Call
     * from an activity context. Returns false when Health Connect is unavailable or the screen
     * could not be opened; the caller can then request the permissions instead.
     */
    fun openPermissionSettings(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return false
        if (!isAvailable(context)) return false
        return Api34.openPermissionSettings(context)
    }

    private fun granted(context: Context, permission: String): Boolean =
        context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    /** Every android.health.connect reference lives here so API 33 never loads those classes. */
    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private object Api34 {

        /**
         * Health Connect SDK extension that added Device.DEVICE_TYPE_HEARABLE. From
         * platforms/android-37.0/data/api-versions.xml: `since="36.1" sdks="34:19,35:19,36:19,0:36.1"`,
         * i.e. platform 36.1, or extension version 19 of the API 34 (UPSIDE_DOWN_CAKE) extension.
         */
        private const val HEARABLE_EXTENSION_VERSION = 19

        fun manager(context: Context): HealthConnectManager? =
            context.getSystemService(HealthConnectManager::class.java)

        fun openPermissionSettings(context: Context): Boolean = try {
            context.startActivity(
                Intent(HealthConnectManager.ACTION_MANAGE_HEALTH_PERMISSIONS)
                    .putExtra(Intent.EXTRA_PACKAGE_NAME, context.packageName)
            )
            true
        } catch (e: RuntimeException) {
            // No activity for it, or the platform refuses it to this app.
            Log.w(TAG, "Health Connect permissions not opened: ${e.javaClass.simpleName}")
            false
        }

        suspend fun writeHeartRate(context: Context, batch: HeartRateBatch, deviceModel: String): Boolean {
            // Health Connect rejects the whole record when one sample is out of range or
            // outside [start, end], so drop such samples instead of losing the minute.
            val samples = batch.samples
                .filter { it.bpm in MIN_BPM..MAX_BPM && it.timeMillis in batch.startMillis..batch.endMillis }
                .map { HeartRateRecord.HeartRateSample(it.bpm.toLong(), Instant.ofEpochMilli(it.timeMillis)) }
            if (samples.isEmpty() || batch.endMillis <= batch.startMillis) return false

            val start = Instant.ofEpochMilli(batch.startMillis)
            val end = Instant.ofEpochMilli(batch.endMillis)
            val record = try {
                HeartRateRecord.Builder(
                    metadata(
                        clientRecordId = "xpods-hr-${batch.startMillis}",
                        recordingMethod = Metadata.RECORDING_METHOD_AUTOMATICALLY_RECORDED,
                        deviceModel = deviceModel
                    ),
                    start,
                    end,
                    samples
                )
                    .setStartZoneOffset(zoneOffsetAt(start))
                    .setEndZoneOffset(zoneOffsetAt(end))
                    .build()
            } catch (e: IllegalArgumentException) {
                Log.w(TAG, "Heart-rate record not built: ${e.javaClass.simpleName}")
                return false
            }
            return insert(context, record)
        }

        suspend fun writeWorkout(
            context: Context,
            startMillis: Long,
            endMillis: Long,
            exerciseType: Int,
            title: String,
            deviceModel: String
        ): Boolean {
            // Health Connect refuses an interval whose end is not after its start.
            if (endMillis <= startMillis) return false
            val start = Instant.ofEpochMilli(startMillis)
            val end = Instant.ofEpochMilli(endMillis)
            val record = try {
                ExerciseSessionRecord.Builder(
                    metadata(
                        clientRecordId = "xpods-workout-$startMillis",
                        recordingMethod = Metadata.RECORDING_METHOD_ACTIVELY_RECORDED,
                        deviceModel = deviceModel
                    ),
                    start,
                    end,
                    exerciseType
                )
                    .setTitle(title)
                    .setStartZoneOffset(zoneOffsetAt(start))
                    .setEndZoneOffset(zoneOffsetAt(end))
                    .build()
            } catch (e: IllegalArgumentException) {
                Log.w(TAG, "Workout record not built: ${e.javaClass.simpleName}")
                return false
            }
            return insert(context, record)
        }

        /** Metadata shared by every record Xpods writes (heart rate and workouts). */
        fun metadata(clientRecordId: String, recordingMethod: Int, deviceModel: String): Metadata =
            Metadata.Builder()
                .setClientRecordId(clientRecordId)
                .setRecordingMethod(recordingMethod)
                .setDevice(device(deviceModel))
                .build()

        private fun device(deviceModel: String): Device {
            if (SdkExtensions.getExtensionVersion(Build.VERSION_CODES.UPSIDE_DOWN_CAKE) >= HEARABLE_EXTENSION_VERSION) {
                try {
                    return deviceBuilder(deviceModel).setType(Device.DEVICE_TYPE_HEARABLE).build()
                } catch (e: IllegalArgumentException) {
                    // The constant is behind the module flag new_device_types; a module with
                    // the flag off rejects it in Device's constructor. Fall back to UNKNOWN.
                }
            }
            return deviceBuilder(deviceModel).setType(Device.DEVICE_TYPE_UNKNOWN).build()
        }

        private fun deviceBuilder(deviceModel: String): Device.Builder =
            Device.Builder()
                .setManufacturer("Apple")
                .setModel(deviceModel)

        private fun zoneOffsetAt(instant: Instant): ZoneOffset =
            ZoneId.systemDefault().rules.getOffset(instant)

        suspend fun insert(context: Context, record: Record): Boolean {
            val manager = manager(context) ?: return false
            return suspendCancellableCoroutine { continuation ->
                try {
                    manager.insertRecords(
                        listOf(record),
                        context.mainExecutor,
                        object : OutcomeReceiver<InsertRecordsResponse, HealthConnectException> {
                            override fun onResult(result: InsertRecordsResponse) {
                                if (continuation.isActive) continuation.resume(true)
                            }

                            override fun onError(error: HealthConnectException) {
                                Log.w(TAG, "Health Connect insert failed: ${error.javaClass.simpleName}")
                                if (continuation.isActive) continuation.resume(false)
                            }
                        }
                    )
                } catch (e: RuntimeException) {
                    // SecurityException when the permission was revoked in the meantime,
                    // IllegalArgumentException for a record the service refuses.
                    Log.w(TAG, "Health Connect insert failed: ${e.javaClass.simpleName}")
                    if (continuation.isActive) continuation.resume(false)
                }
            }
        }
    }
}
