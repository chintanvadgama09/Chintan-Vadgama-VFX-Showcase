package cvapps.startrack

import android.app.Activity
import android.graphics.BitmapFactory
import android.os.Bundle
import android.util.Log
import cvapps.startrack.scan.Fusion
import cvapps.startrack.scan.Ocr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import java.io.File

/** Reads every photo in files/labels and writes files/words/NAME.tsv: "#pass" lines, then text, x0, y0, x1, y1, height, line. */
class DumpActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        MainScope().launch(Dispatchers.Default) {
            val out = File(filesDir, "words").apply { mkdirs() }
            File(filesDir, "labels").listFiles { f -> f.name.endsWith(".jpg") }?.sorted()?.forEach { f ->
                val s = StringBuilder(); Ocr.tap = { n, w -> s.append("#$n\n"); w.forEach { s.append("${it.text}\t${it.x0}\t${it.y0}\t${it.x1}\t${it.y1}\t${it.h}\t${it.line}\n") } }
                val t = System.currentTimeMillis(); val fu = Fusion()
                runCatching { Ocr.still(BitmapFactory.decodeFile(f.path), fu) }.onFailure { Log.e("dump", f.name, it) }
                File(out, f.nameWithoutExtension + ".tsv").writeText(s.toString())
                Log.i("dump", "${f.name} ${System.currentTimeMillis() - t} ms " + fu.solve()?.values?.values?.joinToString { "${it.nu.key}=${it.value}" })
            }
            Ocr.tap = null; Log.i("dump", "ALL DONE")
        }
    }
}
