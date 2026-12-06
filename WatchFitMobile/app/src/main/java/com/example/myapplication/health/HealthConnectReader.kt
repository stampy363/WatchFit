package com.example.myapplication.health

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.OxygenSaturationRecord
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.metadata.DataOrigin
import androidx.health.connect.client.request.AggregateGroupByPeriodRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.Period
import java.time.ZoneId
import kotlin.reflect.KClass

/**
 * Kotlin bridge for the suspend-based Health Connect SDK.
 * Only Zepp-originated data is read. No records are written to Health Connect.
 */
class HealthConnectReader(context: Context) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    interface Callback {
        fun onSuccess(result: HealthReadResult)
        fun onError(message: String)
    }

    fun readLastThirtyDays(callback: Callback) {
        scope.launch {
            try {
                val status = HealthConnectClient.getSdkStatus(appContext, PROVIDER_PACKAGE)
                check(status == HealthConnectClient.SDK_AVAILABLE) {
                    "Health Connect is unavailable or needs an update (status=$status)."
                }

                val client = HealthConnectClient.getOrCreate(appContext, PROVIDER_PACKAGE)
                val granted = client.permissionController.getGrantedPermissions()
                val end = Instant.now()
                val zone = ZoneId.systemDefault()
                // Start at local midnight so daily aggregation buckets line up with the API dashboard.
                val start = LocalDate.now(zone).minusDays(29).atStartOfDay(zone).toInstant()
                val range = TimeRangeFilter.between(start, end)
                // Period aggregation requires LocalDateTime boundaries (not Instant).
                val periodStart = LocalDate.now(zone).minusDays(29).atStartOfDay()
                val periodEnd = LocalDateTime.now(zone)
                val stepsRange = TimeRangeFilter.between(periodStart, periodEnd)
                val metrics = mutableListOf<HealthMetric>()
                val sources = linkedSetOf<String>()

                if (READ_STEPS in granted) {
                    // Steps are cumulative. Health Connect aggregation handles overlapping/duplicate
                    // source records and produces one stable row per local calendar day.
                    val dailyBuckets = client.aggregateGroupByPeriod(
                        AggregateGroupByPeriodRequest(
                            metrics = setOf(StepsRecord.COUNT_TOTAL),
                            timeRangeFilter = stepsRange,
                            timeRangeSlicer = Period.ofDays(1),
                            dataOriginFilter = setOf(DataOrigin(ZEPP_PACKAGE))
                        )
                    )
                    dailyBuckets.forEach { bucket ->
                        val count = bucket.result[StepsRecord.COUNT_TOTAL] ?: 0L
                        if (count > 0L) {
                            sources.add(ZEPP_PACKAGE)
                            val bucketStart = bucket.startTime.atZone(zone).toInstant()
                            // The current day's bucket can end at the next midnight. Clamp it
                            // to now so today's summary query (00:00..now) includes the row.
                            val bucketEndLocal = if (bucket.endTime.isAfter(periodEnd)) periodEnd else bucket.endTime
                            val bucketEnd = bucketEndLocal.atZone(zone).toInstant()
                            metrics.add(
                                HealthMetric(
                                    "steps", count.toDouble(), "steps", bucketEnd.toString(),
                                    bucketStart.toString(), ZEPP_PACKAGE,
                                    "daily-steps:${bucket.startTime.toLocalDate()}", "Daily steps"
                                )
                            )
                        }
                    }
                }

                if (READ_HEART_RATE in granted) {
                    readAll(client, HeartRateRecord::class, range)
                        .filter { it.metadata.dataOrigin.packageName == ZEPP_PACKAGE }
                        .forEach { record ->
                            val source = record.metadata.dataOrigin.packageName
                            sources.add(source)
                            record.samples.forEach { sample ->
                                metrics.add(
                                    HealthMetric(
                                        "heart_rate", sample.beatsPerMinute.toDouble(), "bpm",
                                        sample.time.toString(), record.startTime.toString(), source,
                                        "${record.metadata.id}:hr:${sample.time.toEpochMilli()}",
                                        "Heart-rate sample"
                                    )
                                )
                            }
                        }
                }

                if (READ_OXYGEN_SATURATION in granted) {
                    readAll(client, OxygenSaturationRecord::class, range)
                        .filter { it.metadata.dataOrigin.packageName == ZEPP_PACKAGE }
                        .forEach { record ->
                            val source = record.metadata.dataOrigin.packageName
                            sources.add(source)
                            metrics.add(
                                HealthMetric(
                                    "spo2", record.percentage.value.toDouble(), "%", record.time.toString(),
                                    null, source, "${record.metadata.id}:spo2", "Blood oxygen"
                                )
                            )
                        }
                }

                if (READ_SLEEP in granted) {
                    readAll(client, SleepSessionRecord::class, range)
                        .filter { it.metadata.dataOrigin.packageName == ZEPP_PACKAGE }
                        .forEach { record ->
                            val source = record.metadata.dataOrigin.packageName
                            sources.add(source)
                            val minutes = Duration.between(record.startTime, record.endTime).toMinutes()
                            if (minutes > 0) {
                                metrics.add(
                                    HealthMetric(
                                        "sleep_minutes", minutes.toDouble(), "min", record.endTime.toString(),
                                        record.startTime.toString(), source,
                                        "${record.metadata.id}:sleep", "Sleep session"
                                    )
                                )
                            }
                        }
                }

                if (READ_EXERCISE in granted) {
                    readAll(client, ExerciseSessionRecord::class, range)
                        .filter { it.metadata.dataOrigin.packageName == ZEPP_PACKAGE }
                        .forEach { record ->
                            val source = record.metadata.dataOrigin.packageName
                            sources.add(source)
                            val minutes = Duration.between(record.startTime, record.endTime).toMinutes()
                            if (minutes > 0) {
                                metrics.add(
                                    HealthMetric(
                                        "workout_minutes", minutes.toDouble(), "min", record.endTime.toString(),
                                        record.startTime.toString(), source,
                                        "${record.metadata.id}:workout", "exercise_type_${record.exerciseType}"
                                    )
                                )
                            }
                        }
                }

                metrics.sortByDescending { Instant.parse(it.measuredAt) }
                val result = HealthReadResult(metrics, sources.toList(), start.toString(), end.toString())
                withContext(Dispatchers.Main) { callback.onSuccess(result) }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    callback.onError(e.message ?: e.javaClass.simpleName)
                }
            }
        }
    }

    private suspend fun <T : Record> readAll(
        client: HealthConnectClient,
        recordType: KClass<T>,
        range: TimeRangeFilter
    ): List<T> {
        val output = mutableListOf<T>()
        var pageToken: String? = null
        do {
            val response = client.readRecords(
                ReadRecordsRequest(
                    recordType = recordType,
                    timeRangeFilter = range,
                    dataOriginFilter = setOf(DataOrigin(ZEPP_PACKAGE)),
                    pageSize = 500,
                    pageToken = pageToken
                )
            )
            output.addAll(response.records)
            pageToken = response.pageToken
        } while (!pageToken.isNullOrEmpty())
        return output
    }

    companion object {
        const val PROVIDER_PACKAGE = "com.google.android.apps.healthdata"
        const val ZEPP_PACKAGE = "com.huami.watch.hmwatchmanager"
        const val READ_STEPS = "android.permission.health.READ_STEPS"
        const val READ_HEART_RATE = "android.permission.health.READ_HEART_RATE"
        const val READ_OXYGEN_SATURATION = "android.permission.health.READ_OXYGEN_SATURATION"
        const val READ_SLEEP = "android.permission.health.READ_SLEEP"
        const val READ_EXERCISE = "android.permission.health.READ_EXERCISE"

        @JvmField
        val PERMISSIONS: Set<String> = setOf(
            READ_STEPS,
            READ_HEART_RATE,
            READ_OXYGEN_SATURATION,
            READ_SLEEP,
            READ_EXERCISE
        )
    }
}
