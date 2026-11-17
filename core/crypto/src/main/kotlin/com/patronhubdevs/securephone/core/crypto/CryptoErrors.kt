package com.patronhubdevs.securephone.core.crypto

/**
 * Error taxonomy. Messages are static and never include plaintext, ciphertext, keys, PINs or numbers,
 * so exceptions are safe to surface in UI state (they are still never logged with stack traces).
 */
sealed class CryptoException(message: String, cause: Throwable? = null) : Exception(message, cause)

/** Input is not a valid envelope (too short, bad magic, bad lengths). */
class MalformedEnvelopeException : CryptoException("Encrypted data is malformed")

/** Envelope format version is newer/unknown. */
class UnsupportedFormatException(val version: Int) : CryptoException("Unsupported encrypted data format")

/** The key version referenced by the envelope is not available on this device. */
class UnknownKeyVersionException(val version: Int) : CryptoException("Encryption key version unavailable")

/** The key exists in name only: it was invalidated, wiped or is otherwise unusable. Data is unrecoverable with it. */
class KeyInvalidatedException(cause: Throwable? = null) : CryptoException("Encryption key is invalid or unavailable", cause)

/** Authentication tag mismatch: wrong key, wrong context, or the data was modified. Indistinguishable by design. */
class AuthenticationFailedException : CryptoException("Data failed authentication (modified or wrong key)")

/** Any other unexpected provider failure. */
class CryptoOperationException(cause: Throwable? = null) : CryptoException("Cryptographic operation failed", cause)
