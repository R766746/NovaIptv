package com.nova.iptv.domain.contract

/**
 * Thrown when secure credential storage (Keystore, EncryptedSharedPreferences) is
 * unavailable or fails to persist credentials, tokens, or encryption keys.
 */
open class SecureStorageException(
    message: String = "Secure credential storage is unavailable",
    cause: Throwable? = null,
) : RuntimeException(message, cause)
