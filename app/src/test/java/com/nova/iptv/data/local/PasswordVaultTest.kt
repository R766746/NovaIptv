package com.nova.iptv.data.local

import android.content.SharedPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PasswordVaultTest {

    private class FakeSharedPreferences : SharedPreferences {
        private val values = mutableMapOf<String, Any>()

        override fun getAll(): MutableMap<String, *> = HashMap(values)

        override fun getString(key: String, defValue: String?): String? =
            values[key] as? String ?: defValue

        override fun getStringSet(key: String, defValues: MutableSet<String>?): MutableSet<String>? =
            @Suppress("UNCHECKED_CAST")
            values[key] as? MutableSet<String> ?: defValues

        override fun getInt(key: String, defValue: Int): Int =
            values[key] as? Int ?: defValue

        override fun getLong(key: String, defValue: Long): Long =
            values[key] as? Long ?: defValue

        override fun getFloat(key: String, defValue: Float): Float =
            values[key] as? Float ?: defValue

        override fun getBoolean(key: String, defValue: Boolean): Boolean =
            values[key] as? Boolean ?: defValue

        override fun contains(key: String): Boolean = values.containsKey(key)

        override fun edit(): SharedPreferences.Editor = FakeEditor(this)

        override fun registerOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}

        override fun unregisterOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}

        private class FakeEditor(private val parent: FakeSharedPreferences) : SharedPreferences.Editor {
            private val pending = mutableMapOf<String, Any?>()
            private var clearPending = false

            override fun putString(key: String, value: String?): SharedPreferences.Editor {
                pending[key] = value
                return this
            }

            override fun putStringSet(key: String, values: MutableSet<String>?): SharedPreferences.Editor {
                pending[key] = values
                return this
            }

            override fun putInt(key: String, value: Int): SharedPreferences.Editor {
                pending[key] = value
                return this
            }

            override fun putLong(key: String, value: Long): SharedPreferences.Editor {
                pending[key] = value
                return this
            }

            override fun putFloat(key: String, value: Float): SharedPreferences.Editor {
                pending[key] = value
                return this
            }

            override fun putBoolean(key: String, value: Boolean): SharedPreferences.Editor {
                pending[key] = value
                return this
            }

            override fun remove(key: String): SharedPreferences.Editor {
                pending[key] = null
                return this
            }

            override fun clear(): SharedPreferences.Editor {
                clearPending = true
                return this
            }

            override fun commit(): Boolean {
                apply()
                return true
            }

            override fun apply() {
                if (clearPending) {
                    parent.values.clear()
                    clearPending = false
                }
                for ((k, v) in pending) {
                    if (v == null) {
                        parent.values.remove(k)
                    } else {
                        parent.values[k] = v
                    }
                }
                pending.clear()
            }
        }
    }

    @Test
    fun whenEncryptedStorageIsUnavailablePreserveLegacyReturnsFalseAndWritesNothingToFallback() {
        val legacyFallback = FakeSharedPreferences()
        // prefs is null, simulating Keystore / EncryptedSharedPreferences initialization failure
        val vault = PasswordVault(
            prefs = null,
            legacyFallback = legacyFallback,
            usingFallback = true,
        )

        assertFalse("Secure storage availability flag must be false", vault.isSecureStorageAvailable)

        val result = vault.preserveLegacyPasswordForMigration("test-playlist", "top-secret-password")

        assertFalse("Preserve legacy password must return false when encrypted storage is unavailable", result)
        assertTrue(
            "legacyFallback (nova_vault_fallback) MUST NOT receive any plaintext entries",
            legacyFallback.all.isEmpty(),
        )
        assertEquals("", vault.getSecret("pw_test-playlist"))
    }

    @Test
    fun whenEncryptedStorageIsAvailablePreserveLegacyWritesToEncryptedStorage() {
        val securePrefs = FakeSharedPreferences()
        val legacyFallback = FakeSharedPreferences()
        val vault = PasswordVault(
            prefs = securePrefs,
            legacyFallback = legacyFallback,
            usingFallback = false,
        )

        assertTrue(vault.isSecureStorageAvailable)

        val result = vault.preserveLegacyPasswordForMigration("test-playlist", "valid-secret")

        assertTrue("Preserve legacy password must return true when write succeeds", result)
        assertEquals("valid-secret", securePrefs.getString("pw_test-playlist", null))
        assertTrue("Fallback prefs must remain completely empty", legacyFallback.all.isEmpty())
    }

    @Test
    fun whenEncryptedStorageIsAvailablePreExistingFallbackKeysAreMigratedAndImmediatelyDeleted() {
        val securePrefs = FakeSharedPreferences()
        val legacyFallback = FakeSharedPreferences()

        // Seed pre-existing keys in nova_vault_fallback from older versions
        legacyFallback.edit()
            .putString("pw_playlist1", "pass1")
            .putString("pw_playlist2", "pass2")
            .commit()

        val vault = PasswordVault(
            prefs = securePrefs,
            legacyFallback = legacyFallback,
            usingFallback = false,
        )

        val migratedCount = vault.migrateLegacySecrets()

        assertEquals("Must migrate exactly 2 legacy secrets", 2, migratedCount)
        assertEquals("pass1", securePrefs.getString("pw_playlist1", null))
        assertEquals("pass2", securePrefs.getString("pw_playlist2", null))

        // Immediately deleted from nova_vault_fallback
        assertNull("Key 1 must be deleted from fallback", legacyFallback.getString("pw_playlist1", null))
        assertNull("Key 2 must be deleted from fallback", legacyFallback.getString("pw_playlist2", null))
        assertTrue("Legacy fallback prefs must be empty after migration", legacyFallback.all.isEmpty())
    }

    @Test
    fun staleFallbackNeverOverwritesANewerEncryptedSecret() {
        val securePrefs = FakeSharedPreferences()
        val legacyFallback = FakeSharedPreferences()
        // An old build saved "old-pass" in plaintext while the Keystore was down; the user later
        // changed the password, which went to encrypted storage.
        legacyFallback.edit().putString("pw_playlist1", "old-pass").commit()
        securePrefs.edit().putString("pw_playlist1", "new-pass").commit()
        val vault = PasswordVault(
            prefs = securePrefs,
            legacyFallback = legacyFallback,
            usingFallback = false,
        )

        assertEquals(1, vault.migrateLegacySecrets())

        assertEquals("new-pass", securePrefs.getString("pw_playlist1", null))
        assertEquals("new-pass", vault.getSecret("pw_playlist1"))
        assertNull("The stale plaintext copy must be deleted", legacyFallback.getString("pw_playlist1", null))
    }

    @Test
    fun blankPasswordIsNoOp() {
        val securePrefs = FakeSharedPreferences()
        val legacyFallback = FakeSharedPreferences()
        val vault = PasswordVault(
            prefs = securePrefs,
            legacyFallback = legacyFallback,
            usingFallback = false,
        )

        assertTrue(vault.preserveLegacyPasswordForMigration("blank", ""))
        assertTrue(securePrefs.all.isEmpty())
        assertTrue(legacyFallback.all.isEmpty())
    }
}
