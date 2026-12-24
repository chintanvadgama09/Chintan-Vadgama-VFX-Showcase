package cvapps.startrack.data

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.aggregate.AggregateMetric
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.records.RestingHeartRateRecord
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.WeightRecord
import androidx.health.connect.client.request.AggregateGroupByPeriodRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.Period
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.reflect.KClass

/** One stretch of sleep as an app wrote it down. [asleep] is the time in it that was not spent awake, in milliseconds. */
class Night(val from: Long, val to: Long, val asleep: Long, val by: String) {
    companion object {
        /** Minutes slept per day, counted for the day somebody woke up on. Two apps that saw the same night are not added up: the one that saw more of it counts. */
        fun days(l: List<Night>, z: ZoneId = ZoneId.systemDefault()): Map<Int, Float> = l.filter { it.to > it.from && it.asleep > 0 }.groupBy { Instant.ofEpochMilli(it.to).atZone(z).toLocalDate().toEpochDay().toInt() }.mapValues { (_, day) ->
            day.groupBy { it.by }.values.maxOf { own -> var end = Long.MIN_VALUE; var sum = 0f
                for (n in own.sortedBy { it.from }) { val from = max(n.from, end); if (n.to > from) { sum += n.asleep * ((n.to - from) / (n.to - n.from).toFloat()); end = n.to } }; sum / 60_000f }.coerceAtMost(1200f) }
    }
}

/**
 * What a watch or another health app measured, read from Health Connect, Android's own store for it. Star Track only ever reads, and only the kinds that were allowed.
 * One number a day is kept, next to the goals of the plan, so it syncs to the person's own account like the rest of the diary and goes nowhere else.
 */
object Health {
    /** The names the days are kept under: minutes asleep, the heart at rest, and its average. Steps go where all steps go. */
    const val SLEEP = "sleep"; const val REST = "rest"; const val BEAT = "beat"
    enum class What(val label: String, val icon: String, val permission: String) {
        Steps("Steps", "steps", HealthPermission.getReadPermission(StepsRecord::class)), Sleep("Sleep", "bed", HealthPermission.getReadPermission(SleepSessionRecord::class)),
        Rest("Heart rate at rest", "pulse", HealthPermission.getReadPermission(RestingHeartRateRecord::class)), Beat("Heart rate", "heart", HealthPermission.getReadPermission(HeartRateRecord::class)), Weight("Weight", "scale", HealthPermission.getReadPermission(WeightRecord::class))
    }
    val ASK get() = What.entries.map { it.permission }.toSet()

    /** What is allowed at the moment. Empty until it is connected. */
    var can by mutableStateOf<Set<What>>(emptySet()); private set
    /** When it was read last, in Unix time. */
    var at by mutableLongStateOf(0L); private set
    var busy by mutableStateOf(false); private set
    val on get() = can.isNotEmpty()

    /** 2 it is there, 1 it has to be installed or updated first, 0 it does not exist for this phone. */
    fun state(ctx: Context) = when (runCatching { HealthConnectClient.getSdkStatus(ctx) }.getOrDefault(0)) { HealthConnectClient.SDK_AVAILABLE -> 2; HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED -> 1; else -> 0 }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO); private val ui = Handler(Looper.getMainLooper()); private var tried = 0L
    private fun wanted() = Hub.note("health") == "1"
    /** After somebody allowed at least one thing. */
    fun connect() { Hub.note("health", "1"); refresh(true) }
    /** Gives every permission back. What was read stays in the diary. */
    fun disconnect() { Hub.note("health", null); can = emptySet(); val ctx = Hub.app; scope.launch { runCatching { HealthConnectClient.getOrCreate(ctx).permissionController.revokeAllPermissions() } } }

    /** Reads the last days again, at most every few minutes: when the app comes to the front, and right after connecting. */
    fun refresh(force: Boolean = false) { val now = System.currentTimeMillis(); if (!wanted() || busy || !force && now - tried < 3 * 60_000L) return; tried = now; val ctx = Hub.app; if (state(ctx) != 2) return; busy = true
        // The whole month the first time, and then only the days that can still change.
        val days = if (Hub.note("health.first") == null) 30 else 8
        scope.launch { val r = runCatching { look(ctx, days) }; ui.post { busy = false; r.onSuccess(::take) } } }

    private class Found(val can: Set<What>, val days: Map<Pair<Int, String>, Float>, /** Weigh-ins with their time. */ val kg: List<Pair<Long, Float>>)
    private suspend fun look(ctx: Context, days: Int): Found {
        val c = HealthConnectClient.getOrCreate(ctx); val ok = c.permissionController.getGrantedPermissions(); val can = What.entries.filter { it.permission in ok }.toSet(); val z = ZoneId.systemDefault()
        val first = LocalDate.now().minusDays(days - 1L); val now = LocalDateTime.now(); val out = HashMap<Pair<Int, String>, Float>(); val kg = ArrayList<Pair<Long, Float>>()
        // One kind that cannot be read, for whatever reason, does not hold up the others.
        suspend fun part(w: What, f: suspend () -> Unit) { if (w in can) runCatching { f() } }
        suspend fun <T : Any> daily(m: AggregateMetric<T>, k: String, f: (T) -> Float) = c.aggregateGroupByPeriod(AggregateGroupByPeriodRequest(setOf(m), TimeRangeFilter.between(first.atStartOfDay(), now), Period.ofDays(1))).forEach { r -> r.result[m]?.let { out[r.startTime.toLocalDate().toEpochDay().toInt() to k] = f(it) } }
        suspend fun <T : Record> each(k: KClass<T>, from: Instant, f: (T) -> Unit) { var page: String? = null; var n = 0; do { val r = c.readRecords(ReadRecordsRequest(k, TimeRangeFilter.between(from, Instant.now()), pageToken = page)); r.records.forEach(f); page = r.pageToken } while (page != null && ++n < 40) }
        part(What.Steps) { daily(StepsRecord.COUNT_TOTAL, Habit.STEPS) { it.toFloat() }
            // That total knows only the apps on Health Connect's own list of sources. When it comes out empty, the last week is added up here.
            if (out.isEmpty()) { val l = ArrayList<Triple<Int, String, Long>>(); each(StepsRecord::class, maxOf(first, LocalDate.now().minusDays(7)).atStartOfDay().atZone(z).toInstant()) { l += Triple(it.startTime.atZone(z).toLocalDate().toEpochDay().toInt(), it.metadata.dataOrigin.packageName, it.count) }
                steps(l).forEach { (d, n) -> out[d to Habit.STEPS] = n } } }
        part(What.Rest) { daily(RestingHeartRateRecord.BPM_AVG, REST) { it.toFloat() } }
        part(What.Beat) { daily(HeartRateRecord.BPM_AVG, BEAT) { it.toFloat() } }
        part(What.Sleep) { val l = ArrayList<Night>()
            each(SleepSessionRecord::class, first.atStartOfDay().minusHours(18).atZone(z).toInstant()) { s -> val from = s.startTime.toEpochMilli(); val to = s.endTime.toEpochMilli(); val up = s.stages.filter { it.stage in AWAKE }.sumOf { it.endTime.toEpochMilli() - it.startTime.toEpochMilli() }; l += Night(from, to, to - from - up, s.metadata.dataOrigin.packageName) }
            Night.days(l, z).forEach { (d, m) -> if (d >= first.toEpochDay()) out[d to SLEEP] = m.roundToInt().toFloat() } }
        part(What.Weight) { each(WeightRecord::class, first.atStartOfDay().atZone(z).toInstant()) { kg += it.time.toEpochMilli() to it.weight.inKilograms.toFloat() } }
        return Found(can, out, kg) }
    /** Steps per day out of what each app wrote (day, app, steps). Apps are not added up, because a watch and a phone saw the same walk: the one with the most counts. */
    internal fun steps(l: List<Triple<Int, String, Long>>): Map<Int, Float> = l.groupBy { it.first }.mapValues { (_, day) -> day.groupBy { it.second }.values.maxOf { own -> own.sumOf { it.third } }.toFloat() }
    private val AWAKE = setOf(SleepSessionRecord.STAGE_TYPE_AWAKE, SleepSessionRecord.STAGE_TYPE_OUT_OF_BED, SleepSessionRecord.STAGE_TYPE_AWAKE_IN_BED)

    private fun take(f: Found) = Hub.whenReady { can = f.can; if (f.can.isEmpty()) return@whenReady; at = System.currentTimeMillis(); Hub.note("health.first", "1")
        // Steps never go down: the phone's own sensor, or a number typed in, may know of more.
        val new = f.days.mapNotNull { (k, v) -> val old = Hub.goals[k.first]?.get(k.second) ?: 0f; if (if (k.second == Habit.STEPS) v > old else abs(v - old) >= .5f) Triple(k.first, k.second, v) else null }; if (new.isNotEmpty()) Hub.measured(new)
        // Each weigh-in is taken over once, so one you delete here stays deleted. A day you weighed in on by hand keeps your number.
        val seen = Hub.note("health.kg")?.toLongOrNull() ?: 0L; val kg = f.kg.filter { it.first > seen && it.second in 20f..400f }.sortedBy { it.first }
        kg.associate { Fast.dayOf(it.first) to it.second }.forEach { (d, v) -> if (Hub.weights.none { it.first == d }) Hub.weigh(d, (v * 10).roundToInt() / 10f) }; kg.lastOrNull()?.let { Hub.note("health.kg", "${it.first}") } }
}
