package cvapps.beam

import android.app.Application
import android.content.ComponentCallbacks2

/** Only here for one thing. When Beam is closed or left alone in the background, Android asks it to free memory, and the web view's
 *  engine crashes on that if a video was playing (seen every time on closing). So the web view never hears those calls. */
class App : Application() {
    override fun onTrimMemory(level: Int) {
        if (level < ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) super.onTrimMemory(level)
    }
}
