package cvapps.beam

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Base64
import java.io.File
import java.io.OutputStream

/** Snapshots and clips go to the gallery, in an album called Beam. The page hands them over in pieces. */
object Saver {
    private class Open(val uri: Uri?, val out: OutputStream, val file: File?)
    private val open = HashMap<String, Open>()

    fun begin(ctx: Context, id: String, name: String, mime: String) {
        val video = mime.startsWith("video/")
        val safe = name.replace(Regex("[^A-Za-z0-9._ -]"), "_").take(80)
        if (Build.VERSION.SDK_INT >= 29) {
            val v = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, safe); put(MediaStore.MediaColumns.MIME_TYPE, mime)
                put(MediaStore.MediaColumns.RELATIVE_PATH, (if (video) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_PICTURES) + "/Beam"); put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val uri = ctx.contentResolver.insert(if (video) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v) ?: error("no storage")
            open[id] = Open(uri, ctx.contentResolver.openOutputStream(uri) ?: error("no storage"), null)
        } else {
            val f = File(ctx.getExternalFilesDir(if (video) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_PICTURES), safe)
            open[id] = Open(null, f.outputStream(), f)
        }
    }
    fun part(id: String, b64: String) { open[id]?.out?.write(Base64.decode(b64, Base64.DEFAULT)) }
    /** Where it ended up, to open or share it */
    fun end(ctx: Context, id: String): String {
        val o = open.remove(id) ?: return ""
        o.out.close()
        o.uri?.let { ctx.contentResolver.update(it, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null) }
        return o.uri?.toString() ?: ""
    }
}
