package com.rmc8.mionmobile

import android.content.ComponentName
import android.content.Context
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import androidx.media3.session.SessionToken
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

@RunWith(AndroidJUnit4::class)
class PlaybackServiceDeviceTest {
    @Test
    fun controllerConnectsExecutesCustomCommandsAndControlsPlayer() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val looperThread = HandlerThread("playback-device-test").apply { start() }
        val looper = looperThread.looper
        val handler = Handler(looper)

        fun <T> onLooper(block: () -> T): T {
            if (Looper.myLooper() == looper) return block()
            val result = AtomicReference<Result<T>>()
            val done = CountDownLatch(1)
            handler.post {
                result.set(runCatching(block))
                done.countDown()
            }
            assertTrue("Timed out posting to controller looper", done.await(5, TimeUnit.SECONDS))
            return result.get().getOrThrow()
        }

        val future = MediaController.Builder(context, token)
            .setApplicationLooper(looper)
            .buildAsync()
        try {
            val controller = future.get(15, TimeUnit.SECONDS)
            val deadline = System.currentTimeMillis() + 5_000
            while (!onLooper { controller.isConnected } && System.currentTimeMillis() < deadline) {
                Thread.sleep(50)
            }
            assertTrue("MediaController should be connected", onLooper { controller.isConnected })

            val skipSilence = SessionCommand(PlaybackService.ACTION_SET_SKIP_SILENCE, Bundle.EMPTY)
            val skipFuture = onLooper {
                assertTrue(controller.availableSessionCommands.contains(skipSilence))
                controller.sendCustomCommand(
                    skipSilence,
                    Bundle().apply { putBoolean(PlaybackService.EXTRA_ENABLED, true) },
                )
            }
            val skipResult = skipFuture.get(5, TimeUnit.SECONDS)
            assertEquals(SessionResult.RESULT_SUCCESS, skipResult.resultCode)

            val boost = SessionCommand(PlaybackService.ACTION_SET_VOLUME_BOOST, Bundle.EMPTY)
            val boostFuture = onLooper {
                assertTrue(controller.availableSessionCommands.contains(boost))
                controller.sendCustomCommand(
                    boost,
                    Bundle().apply { putInt(PlaybackService.EXTRA_DB, 3) },
                )
            }
            val boostResult = boostFuture.get(5, TimeUnit.SECONDS)
            assertEquals(SessionResult.RESULT_SUCCESS, boostResult.resultCode)

            onLooper { controller.play() }
            onLooper { controller.pause() }
            onLooper { MediaController.releaseFuture(future) }
        } finally {
            runCatching { onLooper { MediaController.releaseFuture(future) } }
            looper.quitSafely()
            looperThread.join(1_000)
        }
    }
}
