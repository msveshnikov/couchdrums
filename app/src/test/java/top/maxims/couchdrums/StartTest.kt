package top.maxims.couchdrums

import android.Manifest.permission.*
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class) @Config(sdk = [34])
class StartTest {
    @Test fun opensWithoutPermissions() { val a = Robolectric.buildActivity(MainActivity::class.java).setup(); assertFalse(a.get().isFinishing); a.pause().stop().destroy() }
    @Test fun kitFilesAreThere() { val c = ApplicationProvider.getApplicationContext<android.app.Application>()
        val o = org.json.JSONObject(c.assets.open("kit/kit.json").bufferedReader().readText()); assertEquals(9, o.length())
        for (k in o.keys()) for (i in 0 until o.getJSONArray(k).length()) c.assets.open("kit/" + o.getJSONArray(k).getJSONObject(i).getString("file")).use { assertTrue(it.available() > 1000) } }
    /** MediaPipe starts its statistics with the tracker: it must find the stand-in and not fall. */
    @Test fun statisticsGoNowhere() { val c = ApplicationProvider.getApplicationContext<android.app.Application>()
        com.google.mediapipe.tasks.core.logging.TasksStatsLoggerFactory.create(c, "PoseLandmarker", "VIDEO").apply { logSessionStart(); recordCpuInputArrival(1); recordInvocationEnd(1); logSessionEnd() } }
    @Test fun noInternet() { val c = ApplicationProvider.getApplicationContext<android.app.Application>()
        val p = c.packageManager.getPackageInfo(c.packageName, android.content.pm.PackageManager.GET_PERMISSIONS).requestedPermissions.orEmpty().toList(); println(p); assertFalse(INTERNET in p) }
}
