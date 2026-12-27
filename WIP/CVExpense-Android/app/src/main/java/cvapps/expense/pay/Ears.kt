package cvapps.expense.pay

import android.app.Notification
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import cvapps.expense.Hub
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

// The three places where payments are noticed. Only declared in the "full" flavour's manifest (src/full), so the plain app cannot read anything.

/** Bank messages, as they arrive. */
class SmsEar : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        if (!Pays.on || i.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        val parts = runCatching { Telephony.Sms.Intents.getMessagesFromIntent(i) }.getOrNull()?.filterNotNull().orEmpty()
        val from = parts.firstOrNull()?.displayOriginatingAddress ?: return
        if (!Pays.header(from)) return
        val wait = goAsync()
        Pays.hear(parts.joinToString("") { it.displayMessageBody.orEmpty() }, Via.SMS, "sms", System.currentTimeMillis()) { wait.finish() }
    }
}

/** Notifications of payment apps, banks, and bank alerts shown by the mail or messages app. Everything else is let go unread. */
class NoteEar : NotificationListenerService() {
    override fun onNotificationPosted(n: StatusBarNotification?) {
        if (n == null || !Pays.on || n.packageName == packageName || n.notification.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        val pkg = n.packageName; val x = n.notification.extras
        fun s(k: String) = x.getCharSequence(k)?.toString().orEmpty()
        val title = s(Notification.EXTRA_TITLE)
        when {
            pkg in MAIL -> if (Pays.mail && BANK.containsMatchIn(title)) Pays.hear(longest(s(Notification.EXTRA_BIG_TEXT), s(Notification.EXTRA_TEXT)), Via.MAIL, "mail", n.postTime)
            pkg in TEXTS || pkg == Telephony.Sms.getDefaultSmsPackage(this) -> if (Pays.header(title) || BANK.containsMatchIn(title)) Pays.hear(longest(s(Notification.EXTRA_BIG_TEXT), s(Notification.EXTRA_TEXT)), Via.SMS, "sms", n.postTime)
            PAYS.containsMatchIn(pkg) -> Pays.hear(longest(s(Notification.EXTRA_BIG_TEXT), s(Notification.EXTRA_TEXT)).ifEmpty { title }, Via.APP, "app:$pkg", n.postTime, title)
        }
    }
    private fun longest(a: String, b: String) = if (a.length > b.length) a else b

    private companion object {
        val MAIL = setOf("com.google.android.gm", "com.google.android.gm.lite", "com.microsoft.office.outlook", "com.samsung.android.email.provider", "com.yahoo.mobile.client.android.mail")
        val TEXTS = setOf("com.google.android.apps.messaging", "com.samsung.android.messaging", "com.truecaller")
        val BANK = Regex("""\b(?:hdfc|icici|sbi|axis|kotak|idfc|indusind|pnb|bob|canara|yes|federal|au|rbl|union|idbi|indian|central|bandhan)\b.{0,24}\b(?:bank|alerts?|insta ?alerts?|upi|card)\b|state bank|punjab national|bank of (?:baroda|india|maharashtra)|^(?:hdfc|icici|sbi|axis|kotak)$""", RegexOption.IGNORE_CASE)
        /** Payment and bank apps, by the part of their package name that doesn't change. */
        val PAYS = Regex("""nbu\.paisa|phonepe|paytm|npci|\bupi|\.upi|mobikwik|freecharge|dreamplug|naviapp|super\.payments|gokiwi|jupiter|epifi|tatadigital|samsung\.android\.spay|indwin|payzapp|wibmo|snapwork|hdfc|\bsbi|\.sbi|icici|axis|kotak|kbank|bank|idfc|amazon\.mShop""", RegexOption.IGNORE_CASE)
    }
}

/** The buttons under "₹250 · Swiggy". */
class PayTap : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val id = i.getStringExtra("id") ?: return; val wait = goAsync()
        Pays.hush(id)
        Hub.scope.launch { try { withTimeoutOrNull(9000) { if (i.action == "UNDO") Pays.undo(id) else Pays.toTrip(id, i.getStringExtra("trip").orEmpty()) } } finally { wait.finish() } }
    }
}
