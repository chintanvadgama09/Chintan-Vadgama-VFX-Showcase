package cvapps.expense.data

import android.app.Activity
import android.content.Context
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import com.google.android.gms.tasks.Task
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** The web app's Firebase project (same values as CVExpense/js/config.js). These are public identifiers, not secrets. */
object Cloud {
    private const val API_KEY = "AIzaSyC8PECO5SgF7LWWw_8RjETp9Cs8zFbaNhk"
    private const val PROJECT = "cv-expense-ef7de"
    private const val APP_ID = "1:716772148254:web:1bd78ce0167642393c5a0f"
    private const val WEB_CLIENT_ID = "716772148254-8qjkkkqheed8n8mr36qusugfdqukn2sn.apps.googleusercontent.com"

    @Volatile private var app: FirebaseApp? = null

    /** Slow the first time (~100 ms), so call it off the main thread. */
    @Synchronized fun init(ctx: Context): FirebaseApp = app ?: FirebaseApp.initializeApp(
        ctx.applicationContext,
        FirebaseOptions.Builder().setApiKey(API_KEY).setApplicationId(APP_ID).setProjectId(PROJECT)
            .setStorageBucket("$PROJECT.firebasestorage.app").setGcmSenderId("716772148254").build(),
    ).also { app = it }

    fun auth(ctx: Context): FirebaseAuth = FirebaseAuth.getInstance(init(ctx))
    fun db(ctx: Context): FirebaseFirestore = FirebaseFirestore.getInstance(init(ctx))

    fun user(ctx: Context): User? = auth(ctx).currentUser?.let { User(it.uid, it.displayName, it.email, it.photoUrl?.toString()) }

    /** Opens Google's account sheet, then signs in to Firebase with the account picked. */
    suspend fun signIn(activity: Activity) {
        val option = GetSignInWithGoogleOption.Builder(WEB_CLIENT_ID).build()
        val res = CredentialManager.create(activity).getCredential(activity, GetCredentialRequest.Builder().addCredentialOption(option).build())
        val c = res.credential
        check(c is CustomCredential && c.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) { "unexpected credential" }
        auth(activity).signInWithCredential(GoogleAuthProvider.getCredential(GoogleIdTokenCredential.createFrom(c.data).idToken, null)).await()
    }

    suspend fun signOut(ctx: Context) {
        auth(ctx).signOut()
        runCatching { CredentialManager.create(ctx).clearCredentialState(ClearCredentialStateRequest()) }
    }
}

suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { c ->
    addOnCompleteListener { r ->
        val e = r.exception
        if (e != null) c.resumeWithException(e) else if (r.isCanceled) c.cancel() else c.resume(r.result)
    }
}
