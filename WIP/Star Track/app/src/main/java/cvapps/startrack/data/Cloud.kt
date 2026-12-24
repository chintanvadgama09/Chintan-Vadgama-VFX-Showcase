package cvapps.startrack.data

import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.MemoryCacheSettings
import cvapps.startrack.scan.await
import java.security.MessageDigest

class User(val uid: String, val name: String?, val email: String?)

/** The Firebase project, shared with CVExpense. These are public identifiers, not secrets: firestore.rules is what keeps each person's data private. See SETUP.md. */
object Cloud {
    private const val API_KEY = "AIzaSyD4bagp5Nj0f_uiScmHx0WIPSpwXjIbK00"
    private const val PROJECT = "cv-expense-ef7de"
    private const val APP_ID = "1:716772148254:android:9e65a0255418f1f23c5a0f"
    private const val SENDER = "716772148254"
    private const val WEB_CLIENT_ID = "716772148254-8qjkkkqheed8n8mr36qusugfdqukn2sn.apps.googleusercontent.com"

    /** Set by debug builds only, to talk to a Firestore emulator on the PC instead of the real project. */
    internal var test: Pair<String, User>? = null
    @Volatile private var app: FirebaseApp? = null
    private var store: FirebaseFirestore? = null

    /** Slow the first time (about 100 ms), so call it off the main thread. Nothing of Firebase runs before you sign in. */
    @Synchronized private fun init(ctx: Context): FirebaseApp = app ?: FirebaseApp.initializeApp(ctx.applicationContext,
        FirebaseOptions.Builder().setApiKey(API_KEY).setApplicationId(APP_ID).setProjectId(PROJECT).setGcmSenderId(SENDER).build()).also { app = it }
    private fun auth(ctx: Context) = FirebaseAuth.getInstance(init(ctx))
    /** The phone's own database is the offline copy, so Firestore keeps nothing on disk. */
    @Synchronized fun db(ctx: Context): FirebaseFirestore = store ?: FirebaseFirestore.getInstance(init(ctx)).also { f ->
        f.firestoreSettings = FirebaseFirestoreSettings.Builder().setLocalCacheSettings(MemoryCacheSettings.newBuilder().build()).apply { test?.let { setHost(it.first); setSslEnabled(false) } }.build(); store = f }

    fun user(ctx: Context): User? = test?.second ?: auth(ctx).currentUser?.let { User(it.uid, it.displayName, it.email) }

    /** Opens Google's account sheet, then signs in to Firebase with the account picked. */
    suspend fun signIn(a: Activity): User {
        test?.let { return it.second }
        val option = GetSignInWithGoogleOption.Builder(WEB_CLIENT_ID).build()
        val c = CredentialManager.create(a).getCredential(a, GetCredentialRequest.Builder().addCredentialOption(option).build()).credential
        check(c is CustomCredential && c.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) { "unexpected credential" }
        auth(a).signInWithCredential(GoogleAuthProvider.getCredential(GoogleIdTokenCredential.createFrom(c.data).idToken, null)).await()
        return user(a) ?: error("no user")
    }
    suspend fun signOut(ctx: Context) { if (test != null) return; auth(ctx).signOut(); runCatching { CredentialManager.create(ctx).clearCredentialState(ClearCredentialStateRequest()) } }

    /** What went wrong, in plain words. Empty when the person simply closed the sheet. [setup] means the Firebase project needs a step from SETUP.md. */
    class Trouble(val text: String, val setup: Boolean = false)
    fun trouble(e: Throwable, what: String = "That"): Trouble { val m = e.message.orEmpty(); val c = (e as? FirebaseFirestoreException)?.code
        return when {
            // Google reports its own refusals as a "cancellation" too, so only the wording tells them from a person backing out.
            listOf("28444", "developer console", "reauth").any { m.contains(it, true) } -> Trouble("Google does not know this app yet. Add its SHA-1 in Firebase, see SETUP.md.", true)
            e is GetCredentialCancellationException -> Trouble("")
            e is NoCredentialException -> Trouble("Add a Google account to this phone first")
            e is Slow || e is FirebaseNetworkException || c == FirebaseFirestoreException.Code.UNAVAILABLE || c == FirebaseFirestoreException.Code.DEADLINE_EXCEEDED -> Trouble("No internet. Try again when you are back online.")
            c == FirebaseFirestoreException.Code.RESOURCE_EXHAUSTED -> Trouble("The free cloud is full for today. It goes on tomorrow, and nothing on this phone is lost.")
            c == FirebaseFirestoreException.Code.PERMISSION_DENIED -> Trouble("Firebase said no. Publish Star Track's rules there first, see SETUP.md.")
            else -> Trouble("$what did not work (${m.take(80).ifEmpty { e.javaClass.simpleName }})") } }

    /** SHA-1 of the key this copy of the app is signed with. */
    fun fingerprint(ctx: Context): String? = runCatching { val pm = ctx.packageManager
        val sig = if (Build.VERSION.SDK_INT >= 28) pm.getPackageInfo(ctx.packageName, PackageManager.GET_SIGNING_CERTIFICATES).signingInfo!!.apkContentsSigners[0]
        else @Suppress("DEPRECATION", "PackageManagerGetSignatures") pm.getPackageInfo(ctx.packageName, PackageManager.GET_SIGNATURES).signatures!![0]
        MessageDigest.getInstance("SHA-1").digest(sig.toByteArray()).joinToString(":") { "%02X".format(it) } }.getOrNull()
}
