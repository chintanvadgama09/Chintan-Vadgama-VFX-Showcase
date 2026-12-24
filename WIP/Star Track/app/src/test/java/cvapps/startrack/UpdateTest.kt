package cvapps.startrack

import cvapps.startrack.data.Update
import cvapps.startrack.ui.Tour
import org.junit.Assert.*
import org.junit.Test

/** Versions: which is newer, and finding the APK among the releases. */
class UpdateTest {
    @Test fun numbersNotLetters() { assertTrue(Update.newer("2.0.1", "2.0.0")); assertTrue(Update.newer("2.10.0", "2.9.3")); assertTrue(Update.newer("3.0", "2.9.9")); assertFalse(Update.newer("2.0.0", "2.0.0")); assertFalse(Update.newer("2.0", "2.0.0")); assertFalse(Update.newer("1.6.0", "2.0.0")) }

    private fun release(vararg names: String, draft: Boolean = false, trial: Boolean = false, host: String = "https://github.com/x/y/releases/download/t/") = """{"tag_name":"t","draft":$draft,"prerelease":$trial,"assets":[${names.joinToString(",") { """{"name":"$it","size":45000000,"browser_download_url":"$host$it"}""" }}]}"""
    @Test fun findsTheNewestApk() {
        assertNull(Update.read("[]")); assertNull(Update.read("[${release("Couch-1.0.0.apk", "StarTrack.apk", "StarTrack v2.apk")}]"))
        val r = Update.read("[${release("StarTrack-2.0.0.apk")},${release("Couch-9.0.0.apk", "StarTrack-2.1.0.apk")},${release("StarTrack-2.0.5.apk")}]")!!; assertEquals("2.1.0", r.version); assertEquals("https://github.com/x/y/releases/download/t/StarTrack-2.1.0.apk", r.url); assertEquals(45000000L, r.bytes)
        assertEquals("a draft or a trial version is nobody's update", "2.0.0", Update.read("[${release("StarTrack-3.0.0.apk", draft = true)},${release("StarTrack-2.5.0.apk", trial = true)},${release("StarTrack-2.0.0.apk")}]")!!.version)
        assertNull("only from GitHub itself", Update.read("[${release("StarTrack-3.0.0.apk", host = "https://example.com/")}]")) }

    /** The card of the tour covers part of the screen, so its words have to stay few. */
    @Test fun theTourStaysShort() { assertEquals(7, Tour.STOPS.size); Tour.STOPS.forEach { assertTrue(it.title, it.title.length <= 28 && it.text.length <= 190) }; assertEquals(Tour.STOPS.size, Tour.STOPS.map { it.spot }.toSet().size) }
}
