package com.rmc8.mionmobile

import android.app.Application
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowNsdManager
import java.net.InetAddress

class ConnectionSettingsTest {
    @Test
    fun defaultsAndBlankValuesNormalizeToExpectedNetworkOptions() {
        val options = ConnectionSettings().toNetworkOptions()
        assertEquals(false, options.allowSelfSignedCerts)
        assertEquals(defaultUserAgent(), options.userAgent)
        assertTrue(options.customHeaders.isEmpty())
        assertEquals("", options.proxyUrl)

        val blank = ConnectionSettings(
            allowSelfSignedCerts = true,
            userAgent = "   ",
            customHeaders = "X-Test: 123",
            proxyUrl = "  http://proxy.local:8080  ",
        ).toNetworkOptions()
        assertTrue(blank.allowSelfSignedCerts)
        assertEquals(defaultUserAgent(), blank.userAgent)
        assertEquals(mapOf("X-Test" to "123"), blank.customHeaders)
        assertEquals("http://proxy.local:8080", blank.proxyUrl)
    }

    @Test
    fun parseHeadersHandlesWhitespaceColonsAndMalformedLines() {
        val headers = ConnectionSettings.parseHeaders(
            """
            
            X-One: value
              Authorization : Bearer abc:def  
            NoColonLine
            : missing-name
            Empty-Value:
            : AlsoMissing
            X-One: override
            """.trimIndent(),
        )
        assertEquals(
            mapOf(
                "X-One" to "override",
                "Authorization" to "Bearer abc:def",
            ),
            headers,
        )
        assertEquals(emptyMap<String, String>(), ConnectionSettings.parseHeaders(""))
        assertNull(ConnectionSettings.parseHeaders("invalid").entries.firstOrNull())
    }

    @Test
    fun saveAndLoadRoundTripTrimsUserAgentAndProxy() {
        val prefs = FakeSharedPreferences()
        assertEquals(ConnectionSettings(), ConnectionSettings.load(prefs))
        prefs.edit().putString("mion-conn-user-agent", "MionMobile/0.1.0").apply()
        assertEquals(defaultUserAgent(), ConnectionSettings.load(prefs).userAgent)

        val original = ConnectionSettings(
            allowSelfSignedCerts = true,
            userAgent = "  CustomAgent/2.0  ",
            customHeaders = "X-Api-Key: secret",
            proxyUrl = "  socks5://127.0.0.1:1080  ",
        )
        ConnectionSettings.save(prefs, original)
        assertEquals(
            ConnectionSettings(
                allowSelfSignedCerts = true,
                userAgent = "CustomAgent/2.0",
                customHeaders = "X-Api-Key: secret",
                proxyUrl = "socks5://127.0.0.1:1080",
            ),
            ConnectionSettings.load(prefs),
        )

        ConnectionSettings.save(
            prefs,
            ConnectionSettings(userAgent = "  ", proxyUrl = "  "),
        )
        val reloaded = ConnectionSettings.load(prefs)
        assertEquals(defaultUserAgent(), reloaded.userAgent)
        assertEquals("", reloaded.proxyUrl)

        val customVersionLikeAgent = ConnectionSettings(userAgent = "MionMobile/1.2.3")
        ConnectionSettings.save(prefs, customVersionLikeAgent)
        assertEquals(customVersionLikeAgent, ConnectionSettings.load(prefs))
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MionMdnsDiscoveryTest {
    private val app: Application = ApplicationProvider.getApplicationContext()

    private fun shadowManager(): Pair<NsdManager, ShadowNsdManager> {
        val manager = app.getSystemService(NsdManager::class.java)
        return manager to Shadow.extract(manager)
    }

    @Test
    fun resolvesIpv4AndIpv6ServicesAndRemovesLostServices() {
        ShadowNsdManager.reset()
        val (_, shadow) = shadowManager()
        val discovery = MionMdnsDiscovery(app)
        val updates = mutableListOf<List<MionMdnsDiscovery.Server>>()
        val errors = mutableListOf<String>()
        discovery.start({ updates += it }, { errors += it })
        assertTrue(errors.isEmpty())

        val listener = shadow.getDiscoveryListeners("_mion._tcp.")!!.single()
        val v4Info = NsdServiceInfo().apply {
            serviceName = "Mion V4"
            serviceType = "_mion._tcp."
            port = 8080
        }
        listener.onServiceFound(v4Info)
        val v4Resolve = shadow.getResolveListeners(v4Info)!!.single()
        val resolvedV4 = NsdServiceInfo().apply {
            serviceName = "Mion V4"
            port = 8080
            host = InetAddress.getByName("192.168.1.5")
            setHostAddresses(listOf(InetAddress.getByName("192.168.1.5")))
        }
        v4Resolve.onServiceResolved(resolvedV4)
        assertEquals(
            listOf(MionMdnsDiscovery.Server("Mion V4", "http://192.168.1.5:8080")),
            updates.last(),
        )

        val v6Info = NsdServiceInfo().apply {
            serviceName = "Mion V6"
            serviceType = "_mion._tcp."
            port = 9090
        }
        listener.onServiceFound(v6Info)
        val v6Resolve = shadow.getResolveListeners(v6Info)!!.single()
        val v6Host = InetAddress.getByName("fe80::1")
        val resolvedV6 = NsdServiceInfo().apply {
            serviceName = "Mion V6"
            port = 9090
            host = v6Host
            setHostAddresses(listOf(v6Host))
        }
        v6Resolve.onServiceResolved(resolvedV6)
        assertEquals(2, updates.last().size)
        assertTrue(updates.last().any { it.url == "http://[${v6Host.hostAddress}]:9090" })

        listener.onServiceLost(v6Info)
        assertEquals(
            listOf(MionMdnsDiscovery.Server("Mion V4", "http://192.168.1.5:8080")),
            updates.last(),
        )

        val resolvedWithoutHost = NsdServiceInfo().apply { serviceName = "NoHost"; port = 1234 }
        v4Resolve.onServiceResolved(resolvedWithoutHost)
        assertEquals(1, updates.last().size)
    }

    @Test
    fun startIsIdempotentAndStopAllowsRestart() {
        ShadowNsdManager.reset()
        val (_, shadow) = shadowManager()
        val discovery = MionMdnsDiscovery(app)
        val errors = mutableListOf<String>()
        val updates = mutableListOf<List<MionMdnsDiscovery.Server>>()
        discovery.start({ updates += it }, { errors += it })
        discovery.start({ updates += it }, { errors += it })
        assertEquals(1, shadow.getDiscoveryListeners("_mion._tcp.")!!.size)

        val listener = shadow.getDiscoveryListeners("_mion._tcp.")!!.single()
        val info = NsdServiceInfo().apply {
            serviceName = "Mion"
            serviceType = "_mion._tcp."
            port = 8080
        }
        listener.onServiceFound(info)
        val resolve = shadow.getResolveListeners(info)!!.single()
        resolve.onServiceResolved(
            NsdServiceInfo().apply {
                serviceName = "Mion"
                port = 8080
                host = InetAddress.getByName("10.0.0.2")
                setHostAddresses(listOf(InetAddress.getByName("10.0.0.2")))
            },
        )
        assertEquals(1, updates.last().size)

        discovery.stop()
        discovery.stop()
        assertTrue(errors.isEmpty())
    }
}
