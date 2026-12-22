package cvapps.startrack

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Bundle
import android.util.Log
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.common.InputImage
import cvapps.startrack.data.Cloud
import cvapps.startrack.data.Qr
import cvapps.startrack.data.User
import cvapps.startrack.data.Wire

/** Test builds only: opens the app signed in as a made-up person, talking to a Firestore emulator on the PC (port 8182) instead of the real Firebase project. */
class TestActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val who = intent.getStringExtra("uid") ?: "asha"; Cloud.test = "10.0.2.2:8182" to User(who, who.replaceFirstChar { it.uppercase() }, "$who@example.com")
        // Does Google's own scanner read the QR code that Qr.kt draws?
        val c = Wire.newCode(); val m = Qr.make(Wire.QR + c); val k = 12; val s = (Qr.SIZE + 8) * k; val b = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        for (y in 0 until s) for (x in 0 until s) b.setPixel(x, y, if (m.getOrNull(y / k - 4)?.getOrNull(x / k - 4) == true) Color.BLACK else Color.WHITE)
        BarcodeScanning.getClient().process(InputImage.fromBitmap(b, 0)).addOnSuccessListener { l -> Log.i("startrack-test", "QR ${l.firstOrNull()?.rawValue?.let(Wire::code) == c}") }.addOnFailureListener { Log.i("startrack-test", "QR failed", it) }
        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); finish()
    }
}
