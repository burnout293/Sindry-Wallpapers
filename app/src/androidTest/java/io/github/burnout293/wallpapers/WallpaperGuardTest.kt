package io.github.burnout293.wallpapers

import android.app.PendingIntent
import android.app.WallpaperManager.FLAG_LOCK
import android.app.WallpaperManager.FLAG_SYSTEM
import android.app.job.JobScheduler
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.SharedPreferences
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.burnout293.wallpapers.engine.WallpaperGuard
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** The loss of the wallpaper after an update, with a pretend Android. The settings are kept apart from those of the app. */
@RunWith(AndroidJUnit4::class)
class WallpaperGuardTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val app = instrumentation.targetContext.applicationContext
    private val context = object : ContextWrapper(app) {
        override fun getSharedPreferences(name: String, mode: Int): SharedPreferences = app.getSharedPreferences("$name-test", mode)
    }
    private val jobs get() = app.getSystemService(JobScheduler::class.java)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var places = 0
    private var installed = System.currentTimeMillis() - 5_000

    @Before fun prepare() = clean()

    @After fun leave() {
        scope.cancel()
        clean()
    }

    private fun clean() {
        app.getSharedPreferences("guard-test", Context.MODE_PRIVATE).edit().clear().commit()
        jobs.cancel(WallpaperGuard.CHECK)
    }

    /** The app starts again. A screen is shown: the news goes there, not in a notification. */
    private fun guard() = WallpaperGuard(
        context, scope, { places }, { installed }, { true },
        { PendingIntent.getActivity(app, 0, Intent(app, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE) },
    ).also { on { it.start() } }

    private fun on(action: () -> Unit) = instrumentation.runOnMainSync(action)

    private fun lostAfterUpdate(before: Int, after: Int): Boolean {
        clean()
        places = before
        guard().let { on(it::look) }
        installed++
        places = 0
        val guard = guard()
        assertNotNull("looks again later", jobs.getPendingJob(WallpaperGuard.CHECK))
        // Too soon to know: nothing is concluded.
        on(guard::look)
        assertEquals(false, guard.lost.value)
        places = after
        on(guard::check)
        return guard.lost.value
    }

    @Test fun tellsALossOnce() {
        assertEquals(true, lostAfterUpdate(FLAG_SYSTEM, 0))
        val guard = guard()
        assertEquals("remembered until told", true, guard.lost.value)
        on(guard::heard)
        on(guard::check)
        assertEquals(false, guard.lost.value)
        assertEquals(false, guard().lost.value)
    }

    @Test fun concludesAtOnceLongAfterTheUpdate() {
        places = FLAG_SYSTEM
        installed -= 600_000
        guard().let { on(it::look) }
        installed += 60_000
        places = 0
        val guard = guard()
        on(guard::look)
        assertEquals(true, guard.lost.value)
    }

    @Test fun theLockScreenCountsToo() {
        assertEquals(true, lostAfterUpdate(FLAG_SYSTEM or FLAG_LOCK, FLAG_SYSTEM))
        assertEquals(true, lostAfterUpdate(FLAG_LOCK, 0))
    }

    @Test fun saysNothingOnceSetAgain() {
        assertEquals(true, lostAfterUpdate(FLAG_SYSTEM, 0))
        val guard = guard()
        on(guard::arrived)
        assertEquals(false, guard.lost.value)
        assertEquals(false, guard().lost.value)
    }

    @Test fun saysNothingWhenItCameBack() {
        assertEquals(false, lostAfterUpdate(FLAG_SYSTEM, FLAG_SYSTEM))
        assertEquals(false, lostAfterUpdate(FLAG_LOCK, FLAG_LOCK))
    }

    @Test fun saysNothingWhenTheUserRemovedIt() {
        places = FLAG_SYSTEM
        guard().let {
            on(it::look)
            places = 0
            on(it::left)
            Thread.sleep(3_500)
        }
        installed++
        val guard = guard()
        assertNull("nothing to look at", jobs.getPendingJob(WallpaperGuard.CHECK))
        on(guard::check)
        assertEquals(false, guard.lost.value)
    }

    @Test fun saysNothingWhenRemovedJustAfterTheUpdate() {
        places = FLAG_SYSTEM
        guard().let { on(it::look) }
        installed++
        val guard = guard()
        places = 0
        on(guard::left)
        Thread.sleep(3_500)
        on(guard::check)
        assertEquals(false, guard.lost.value)
    }

    @Test fun saysNothingWithoutAnUpdate() {
        places = FLAG_SYSTEM
        guard().let { on(it::look) }
        places = 0
        val guard = guard()
        on(guard::check)
        assertEquals(false, guard.lost.value)
    }
}
