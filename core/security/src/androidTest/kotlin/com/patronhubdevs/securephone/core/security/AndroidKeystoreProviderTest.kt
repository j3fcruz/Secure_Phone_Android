package com.patronhubdevs.securephone.core.security

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.patronhubdevs.securephone.core.crypto.AeadCryptoEngine
import com.patronhubdevs.securephone.core.crypto.AuthenticationFailedException
import com.patronhubdevs.securephone.core.crypto.BlindIndexer
import com.patronhubdevs.securephone.core.crypto.UnknownKeyVersionException
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** DEVICE/EMULATOR test (not run in the authoring sandbox). Exercises the real Android Keystore. */
@RunWith(AndroidJUnit4::class)
class AndroidKeystoreProviderTest {
    private lateinit var keys: AndroidKeystoreKeyMaterialProvider
    private lateinit var engine: AeadCryptoEngine
    private val plain = "+14155550123".toByteArray()
    private val ctx = "t".toByteArray()

    @Before fun setUp() { keys = AndroidKeystoreKeyMaterialProvider(); keys.availableVersions().forEach(keys::retireVersion); engine = AeadCryptoEngine(keys) }
    @After fun tearDown() { keys.availableVersions().forEach(keys::retireVersion) }

    @Test fun roundTripThroughRealKeystore() = assertArrayEquals(plain, engine.decrypt(engine.encrypt(plain, ctx), ctx))

    @Test fun keyMaterialIsNotExportable() = assertNull(keys.aeadKey(keys.currentVersion()).encoded)

    @Test fun ivIsGeneratedByKeystoreAndUnique() {
        val ivs = HashSet<String>()
        repeat(2_000) { assertTrue(ivs.add(engine.encrypt(plain, ctx).copyOfRange(5, 17).joinToString(","))) }
    }

    @Test fun tamperedCiphertextRejected() {
        val e = engine.encrypt(plain, ctx); e[e.size - 1] = (e[e.size - 1].toInt() xor 1).toByte()
        assertThrows(AuthenticationFailedException::class.java) { engine.decrypt(e, ctx) }
    }

    @Test fun rotationAndRetirementBehaveLikeTheJvmModel() {
        val old = engine.encrypt(plain, ctx)
        assertEquals(2, keys.createNextVersion())
        assertEquals(2, engine.keyVersionOf(engine.encrypt(plain, ctx)))
        val migrated = engine.reencryptToCurrent(old, ctx)!!
        keys.retireVersion(1)
        assertArrayEquals(plain, engine.decrypt(migrated, ctx))
        assertThrows(UnknownKeyVersionException::class.java) { engine.decrypt(old, ctx) }
    }

    @Test fun blindIndexStableAcrossProviderInstances() {
        val a = BlindIndexer(keys).currentIndex("blocked", "4155550123")
        val b = BlindIndexer(AndroidKeystoreKeyMaterialProvider()).currentIndex("blocked", "4155550123")
        assertEquals(a.first, b.first); assertArrayEquals(a.second, b.second)
    }

    @Test fun protectionLevelIsReported() { keys.currentVersion(); assertTrue(keys.protection.name.isNotEmpty()) }
}
