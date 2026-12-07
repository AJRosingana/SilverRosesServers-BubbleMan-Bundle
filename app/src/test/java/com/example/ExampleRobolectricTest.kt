package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.core.arbiter.SurfacePermissionArbiter
import com.example.core.engine.BackgroundComputeEngine
import com.example.core.model.BubbleScopedCommand
import com.example.core.model.SurfaceLifecycleState
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `read app name from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("BubbleScope", appName)
    }

    @Test
    fun `lower permissive bubble cannot supersede primary or kill background compute`() {
        val engine = BackgroundComputeEngine(Dispatchers.Default)
        val arbiter = SurfacePermissionArbiter(engine)

        arbiter.registerPrimaryAttached(taskId = 10, isInMultiWindow = false)
        arbiter.registerBubbleOpened(taskId = 25, lowerPermissive = true)

        val teardownDecision = arbiter.dispatchScopedBubbleCommand(
            BubbleScopedCommand.AttemptPrimaryTeardown,
        )
        val killComputeDecision = arbiter.dispatchScopedBubbleCommand(
            BubbleScopedCommand.AttemptKillBackgroundCompute,
        )

        assertFalse(teardownDecision.allowed)
        assertFalse(killComputeDecision.allowed)
        assertEquals(SurfaceLifecycleState.ACTIVE, arbiter.telemetry.value.primaryState)
        assertTrue(arbiter.telemetry.value.blockedSupersedes >= 2)
        assertTrue(engine.runningJobCount() >= 1)
        engine.pauseAll()
    }
}
