package app.socle.party

import app.socle.data.SavedParty
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import kotlin.math.ceil

/** Règles du code : quatre chiffres, et 30 secondes d'attente après cinq essais ratés. */
class PartyLock(
    initial: SavedParty,
    private val now: () -> Long = System::currentTimeMillis,
    private val save: (SavedParty) -> Unit,
) {
    var state = initial
        private set(v) { field = v; save(v) }

    val hasCode get() = state.hash.isNotEmpty()
    val locked get() = state.locked

    /** Secondes à attendre avant le prochain essai. */
    fun waitSeconds(): Int {
        val left = state.waitUntil - now()
        // Si l'horloge du téléphone a reculé, on n'attend jamais plus que prévu.
        if (left > WAIT_MS) state = state.copy(waitUntil = now() + WAIT_MS)
        return ceil(left.coerceIn(0, WAIT_MS) / 1000.0).toInt()
    }

    fun setCode(code: String) {
        require(code.length == 4 && code.all { it.isDigit() })
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }.hex()
        state = state.copy(salt = salt, hash = hash(code, salt), bad = 0, waitUntil = 0)
    }

    fun lock(previousFilter: Int = 0) {
        check(hasCode)
        state = state.copy(locked = true, bad = 0, waitUntil = 0, previousFilter = previousFilter)
    }

    enum class Result { OPEN, WRONG, WAIT }

    fun tryUnlock(code: String): Result {
        if (waitSeconds() > 0) return Result.WAIT
        if (MessageDigest.isEqual(hash(code, state.salt).toByteArray(), state.hash.toByteArray())) {
            state = state.copy(locked = false, bad = 0, waitUntil = 0)
            return Result.OPEN
        }
        val bad = state.bad + 1
        state = state.copy(bad = bad, waitUntil = if (bad % 5 == 0) now() + WAIT_MS else 0)
        return if (bad % 5 == 0) Result.WAIT else Result.WRONG
    }

    private fun hash(code: String, salt: String): String =
        SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            .generateSecret(PBEKeySpec(code.toCharArray(), salt.toByteArray(), 20_000, 256)).encoded.hex()

    private fun ByteArray.hex() = joinToString("") { "%02x".format(it) }

    private companion object { const val WAIT_MS = 30_000L }
}
