package com.vara.mediatracker.data.prefs

import android.content.Context
import android.content.SharedPreferences
import android.util.Base64
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.security.KeyStore
import javax.crypto.SecretKey
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PreferencesManagerTest {
    private lateinit var context: Context
    private lateinit var prefs: SharedPreferences
    private lateinit var secrets: SharedPreferences

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        prefs = context.getSharedPreferences("media_tracker_prefs", Context.MODE_PRIVATE)
        secrets = context.getSharedPreferences("media_tracker_secrets", Context.MODE_PRIVATE)
        clearStorage()
    }

    @After
    fun tearDown() {
        clearStorage()
    }

    @Test
    fun setters_encryptAtRestAndRoundTripAcrossManagerInstances() {
        val manager = PreferencesManager(context)
        manager.supabaseUrl = "  https://example.supabase.co  "
        manager.supabaseAnonKey = "  anon-key  "
        manager.syncKey = "  sync-key  "
        manager.tmdbApiKey = "  tmdb-key  "

        val expected = mapOf(
            "supabase_url" to "https://example.supabase.co",
            "supabase_anon_key" to "anon-key",
            "sync_key" to "sync-key",
            "tmdb_api_key" to "tmdb-key"
        )
        assertEquals(expected, readCredentials(manager))
        assertEncryptedWithoutPlaintext(expected)

        val firstSyncCiphertext = secrets.getString("sync_key_ciphertext", null)
        manager.syncKey = "sync-key"
        assertNotEquals(firstSyncCiphertext, secrets.getString("sync_key_ciphertext", null))
        assertEquals(expected, readCredentials(PreferencesManager(context)))

        val keyStore = KeyStore.getInstance(AndroidCredentialCipher.ANDROID_KEYSTORE).apply { load(null) }
        val key = keyStore.getKey(AndroidCredentialCipher.KEY_ALIAS, null) as SecretKey
        assertEquals("AES", key.algorithm)
    }

    @Test
    fun saveCredentials_encryptsEveryValueAndRoundTrips() {
        val manager = PreferencesManager(context)
        manager.saveCredentials(
            supabaseUrl = " https://example.supabase.co ",
            supabaseAnonKey = " anon-key ",
            syncKey = " sync-key ",
            tmdbApiKey = " tmdb-key "
        )

        val expected = mapOf(
            "supabase_url" to "https://example.supabase.co",
            "supabase_anon_key" to "anon-key",
            "sync_key" to "sync-key",
            "tmdb_api_key" to "tmdb-key"
        )
        assertEquals(expected, readCredentials(manager))
        assertEncryptedWithoutPlaintext(expected)
        assertEquals(expected, readCredentials(PreferencesManager(context)))
    }

    @Test
    fun plaintextSecrets_areEncryptedAndRemovedOnlyAfterReadBack() {
        val expected = sampleCredentials()
        val editor = secrets.edit()
        expected.forEach { (key, value) -> editor.putString(key, value) }
        assertTrue(editor.commit())

        val manager = PreferencesManager(context)

        assertEquals(expected, readCredentials(manager))
        assertEncryptedWithoutPlaintext(expected)
    }

    @Test
    fun legacyBackedUpCredentials_areEncryptedAndRemovedOnlyAfterReadBack() {
        val expected = sampleCredentials()
        val editor = prefs.edit()
        expected.forEach { (key, value) -> editor.putString(key, value) }
        assertTrue(editor.commit())

        val manager = PreferencesManager(context)

        assertEquals(expected, readCredentials(manager))
        assertEncryptedWithoutPlaintext(expected)
        expected.keys.forEach { key -> assertFalse(prefs.contains(key)) }
    }

    @Test
    fun emptySecretPlaceholder_doesNotHideLegacyCredential() {
        prefs.edit().putString("sync_key", "legacy-key").commit()
        secrets.edit().putString("sync_key", "").commit()

        val manager = PreferencesManager(context)

        assertEquals("legacy-key", manager.syncKey)
        assertFalse(secrets.contains("sync_key"))
        assertFalse(prefs.contains("sync_key"))
        assertNotEquals("legacy-key", secrets.getString("sync_key_ciphertext", null))
    }

    @Test
    fun mixedLegacyLocations_areMigratedIndependently() {
        val expected = sampleCredentials()
        val secretsEditor = secrets.edit()
        val prefsEditor = prefs.edit()
        expected.entries.forEachIndexed { index, (key, value) ->
            if (index % 2 == 0) secretsEditor.putString(key, value) else prefsEditor.putString(key, value)
        }
        assertTrue(secretsEditor.commit())
        assertTrue(prefsEditor.commit())

        val manager = PreferencesManager(context)

        assertEquals(expected, readCredentials(manager))
        assertEncryptedWithoutPlaintext(expected)
        expected.keys.forEach { key -> assertFalse(prefs.contains(key)) }
    }

    @Test
    fun failedReadBack_keepsPlaintextUntilDecryptionSucceeds() {
        val expected = sampleCredentials()
        val secretsEditor = secrets.edit()
        val prefsEditor = prefs.edit()
        expected.entries.forEachIndexed { index, (key, value) ->
            if (index % 2 == 0) secretsEditor.putString(key, value) else prefsEditor.putString(key, value)
        }
        assertTrue(secretsEditor.commit())
        assertTrue(prefsEditor.commit())

        var canDecrypt = false
        val cipher = object : CredentialCipher {
            override fun encrypt(plaintext: String) = "cipher:$plaintext"

            override fun decrypt(ciphertext: String): String? =
                if (canDecrypt && ciphertext.startsWith("cipher:")) {
                    ciphertext.removePrefix("cipher:")
                } else {
                    null
                }
        }

        val failedMigration = PreferencesManager(context, cipher)
        assertEquals(expected, readCredentials(failedMigration))
        expected.keys.forEach { key ->
            assertTrue(secrets.contains(key) || prefs.contains(key))
        }

        canDecrypt = true
        val retry = PreferencesManager(context, cipher)
        assertEquals(expected, readCredentials(retry))
        assertEncryptedWithoutPlaintext(expected)
        expected.keys.forEach { key -> assertFalse(prefs.contains(key)) }
    }

    @Test
    fun tamperedCiphertext_isNeverReturnedAndPlaintextCanBeReMigrated() {
        val manager = PreferencesManager(context)
        manager.syncKey = "current-key"
        val original = requireNotNull(secrets.getString("sync_key_ciphertext", null))
        val tamperedBytes = Base64.decode(original, Base64.NO_WRAP)
        tamperedBytes[tamperedBytes.lastIndex] = (tamperedBytes.last().toInt() xor 1).toByte()
        val tampered = Base64.encodeToString(tamperedBytes, Base64.NO_WRAP)
        secrets.edit()
            .putString("sync_key_ciphertext", tampered)
            .putString("sync_key", "legacy-key")
            .commit()

        val migrated = PreferencesManager(context)

        assertEquals("legacy-key", migrated.syncKey)
        assertFalse(secrets.contains("sync_key"))
        assertNotEquals(tampered, secrets.getString("sync_key_ciphertext", null))
    }

    private fun clearStorage() {
        prefs.edit().clear().commit()
        secrets.edit().clear().commit()
        val keyStore = KeyStore.getInstance(AndroidCredentialCipher.ANDROID_KEYSTORE).apply { load(null) }
        if (keyStore.containsAlias(AndroidCredentialCipher.KEY_ALIAS)) {
            keyStore.deleteEntry(AndroidCredentialCipher.KEY_ALIAS)
        }
    }

    private fun sampleCredentials() = mapOf(
        "supabase_url" to "https://example.supabase.co",
        "supabase_anon_key" to "anon-key",
        "sync_key" to "sync-key",
        "tmdb_api_key" to "tmdb-key"
    )

    private fun readCredentials(manager: PreferencesManager) = mapOf(
        "supabase_url" to manager.supabaseUrl,
        "supabase_anon_key" to manager.supabaseAnonKey,
        "sync_key" to manager.syncKey,
        "tmdb_api_key" to manager.tmdbApiKey
    )

    private fun assertEncryptedWithoutPlaintext(expected: Map<String, String>) {
        expected.forEach { (key, plaintext) ->
            assertFalse("Plaintext remains for $key", secrets.contains(key))
            val encrypted = secrets.getString("${key}_ciphertext", null)
            assertNotNull("Ciphertext missing for $key", encrypted)
            assertNotEquals(plaintext, encrypted)
        }
    }
}
