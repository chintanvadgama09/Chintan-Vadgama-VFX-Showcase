package cvapps.startrack

import android.app.Activity
import android.os.Bundle
import android.util.Log
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.RestingHeartRateRecord
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.WeightRecord
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.units.Mass
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId

/** Test builds only: writes a week of made-up steps, sleep, heart rate and weight into Health Connect, as a watch would. */
class WatchActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) { super.onCreate(savedInstanceState)
        MainScope().launch(Dispatchers.Default) { runCatching { val c = HealthConnectClient.getOrCreate(applicationContext); val z = ZoneId.systemDefault(); val m = Metadata.manualEntry()
            val l = (0L..6L).flatMap { i -> val d = LocalDate.now().minusDays(i); fun at(h: Int, min: Int = 0) = d.atTime(h, min).atZone(z).toInstant()
                val o = z.rules.getOffset(at(1)); val up = at(5, 5 + (i * 9).toInt()); val bed = up.minus(Duration.ofMinutes(if (i == 0L) 290 else 400 + i * 12))
                listOf(SleepSessionRecord(bed, o, up, o, m, stages = listOf(SleepSessionRecord.Stage(bed, bed.plusSeconds(600), SleepSessionRecord.STAGE_TYPE_AWAKE), SleepSessionRecord.Stage(bed.plusSeconds(600), up, SleepSessionRecord.STAGE_TYPE_LIGHT))), StepsRecord(at(6), o, at(6, 40), o, 3200 + i * 900, m), RestingHeartRateRecord(at(5, 5), o, 58 + i, m),
                    HeartRateRecord(at(6), o, at(6, 40), o, listOf(HeartRateRecord.Sample(at(6, 5), 92), HeartRateRecord.Sample(at(6, 30), 110)), m)) + if (i % 3 == 1L) listOf(WeightRecord(at(6, 45), o, Mass.kilograms(64.5 + i * .1), m)) else emptyList() }
            Log.i("startrack-test", "HEALTH wrote ${c.insertRecords(l).recordIdsList.size}") }.onFailure { Log.i("startrack-test", "HEALTH failed", it) }; finish() } }
}
