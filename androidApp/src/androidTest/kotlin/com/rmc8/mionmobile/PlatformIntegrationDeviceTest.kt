package com.rmc8.mionmobile

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.service.quicksettings.TileService
import androidx.biometric.BiometricManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.android.gms.cast.framework.CastContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PlatformIntegrationDeviceTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Test
    fun castOptionsProviderAndCastContextInitialize() {
        val provider = CastOptionsProvider()
        var receiverId: String? = null
        var extraProviders: List<Any>? = null
        var castContext: CastContext? = null
        var sessionManagerPresent = false
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            receiverId = provider.getCastOptions(context).receiverApplicationId
            extraProviders = provider.getAdditionalSessionProviders(context)
            val resolved = CastContext.getSharedInstance(context)
            castContext = resolved
            sessionManagerPresent = resolved.sessionManager != null
        }
        assertEquals("CC1AD845", receiverId)
        assertNull(extraProviders)
        assertNotNull(castContext)
        assertTrue(sessionManagerPresent)
    }

    @Test
    fun quickSettingsTileIsRegisteredAndAcceptsListeningRequest() {
        val services = context.packageManager.queryIntentServices(
            Intent(TileService.ACTION_QS_TILE),
            PackageManager.GET_META_DATA,
        ).map { it.serviceInfo }
        val tile = services.single { it.name == MionTileService::class.java.name }
        assertTrue(tile.exported)
        assertEquals(Manifest.permission.BIND_QUICK_SETTINGS_TILE, tile.permission)

        TileService.requestListeningState(context, ComponentName(context, MionTileService::class.java))
    }

    @Test
    fun biometricAvailabilityMatchesHelperAndReturnsKnownStatus() {
        val manager = BiometricManager.from(context)
        val status = manager.canAuthenticate(BIOMETRIC_AUTHENTICATORS)
        assertEquals(status == BiometricManager.BIOMETRIC_SUCCESS, canUseBiometric(context))
        assertTrue(
            status in setOf(
                BiometricManager.BIOMETRIC_SUCCESS,
                BiometricManager.BIOMETRIC_ERROR_HW_UNAVAILABLE,
                BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED,
                BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE,
                BiometricManager.BIOMETRIC_ERROR_SECURITY_UPDATE_REQUIRED,
            ),
        )
    }
}
