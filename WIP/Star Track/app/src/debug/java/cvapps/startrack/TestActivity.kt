package cvapps.startrack

import android.app.Activity
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.util.Log
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.common.InputImage
import cvapps.startrack.data.Cloud
import cvapps.startrack.data.Qr
import cvapps.startrack.data.User
import cvapps.startrack.data.Wire

private fun use(who: String) { Cloud.test = "10.0.2.2:8182" to User(who, who.replaceFirstChar { it.uppercase() }, "$who@example.com") }

/** Test builds only: a process that Android starts by itself, for a job or an alarm, knows the made-up person too. */
class TestStart : ContentProvider() {
    override fun onCreate(): Boolean { context?.getSharedPreferences("test", 0)?.getString("uid", null)?.let(::use); return true }
    override fun query(u: Uri, p: Array<String>?, s: String?, a: Array<String>?, o: String?) = null
    override fun getType(u: Uri) = null
    override fun insert(u: Uri, v: ContentValues?) = null
    override fun delete(u: Uri, s: String?, a: Array<String>?) = 0
    override fun update(u: Uri, v: ContentValues?, s: String?, a: Array<String>?) = 0
}

/** Test builds only: opens the app signed in as a made-up person, talking to a Firestore emulator on the PC (port 8182) instead of the real Firebase project. */
class TestActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val who = intent.getStringExtra("uid") ?: "asha"; getSharedPreferences("test", 0).edit().putString("uid", who).commit(); use(who)
        // Does Google's own scanner read the QR code that Qr.kt draws?
        val c = Wire.newCode(); val m = Qr.make(Wire.QR + c); val k = 12; val s = (Qr.SIZE + 8) * k; val b = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        for (y in 0 until s) for (x in 0 until s) b.setPixel(x, y, if (m.getOrNull(y / k - 4)?.getOrNull(x / k - 4) == true) Color.BLACK else Color.WHITE)
        BarcodeScanning.getClient().process(InputImage.fromBitmap(b, 0)).addOnSuccessListener { l -> Log.i("startrack-test", "QR ${l.firstOrNull()?.rawValue?.let(Wire::code) == c}") }.addOnFailureListener { Log.i("startrack-test", "QR failed", it) }
        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); finish()
    }
}
