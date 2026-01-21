package com.example.mindgallery.ui.profile

import android.content.Context
import android.content.SharedPreferences
import android.util.Base64
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Lưu trữ user local bằng SharedPreferences (không dùng JSON, không dùng serialization).
 */
class AuthRepository(ctx: Context) {

    private val prefs: SharedPreferences =
        ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun isLoggedIn(): Boolean = getUser() != null

    fun getUser(): User? {
        val username = prefs.getString(KEY_USERNAME, null) ?: return null
        val passHash = prefs.getString(KEY_PASS_HASH, null) ?: return null
        val salt     = prefs.getString(KEY_SALT, null) ?: return null
        val avatar   = prefs.getString(KEY_AVATAR_URI, null)
        return User(username = username, passHash = passHash, salt = salt, avatarUri = avatar)
    }

    fun logout() {
        prefs.edit()
            .remove(KEY_USERNAME)
            .remove(KEY_PASS_HASH)
            .remove(KEY_SALT)
            .remove(KEY_AVATAR_URI)
            .apply()
    }

    /** Đăng ký: username là duy nhất (case-insensitive). */
    fun register(username: String, password: String, avatarUri: String? = null): Result<User> {
        val u = getUser()
        if (u != null) return Result.failure(IllegalStateException("Already logged in"))

        val salt = randomSalt()
        val (hashB64, saltB64) = hash(password, salt)

        val newUser = User(
            username = username.trim(),
            passHash = hashB64,
            salt = saltB64,
            avatarUri = avatarUri
        )

        save(newUser)
        return Result.success(newUser)
    }

    fun login(username: String, password: String): Result<User> {
        val u = getUser() ?: return Result.failure(IllegalStateException("No account found"))
        if (!u.username.equals(username.trim(), ignoreCase = true)) {
            return Result.failure(IllegalArgumentException("Wrong username"))
        }
        val ok = verify(password, u.salt, u.passHash)
        return if (ok) Result.success(u) else Result.failure(IllegalArgumentException("Wrong password"))
    }

    fun changePassword(oldPass: String, newPass: String): Result<Unit> {
        val u = getUser() ?: return Result.failure(IllegalStateException("Not logged in"))
        if (!verify(oldPass, u.salt, u.passHash)) {
            return Result.failure(IllegalArgumentException("Old password incorrect"))
        }
        val salt = randomSalt()
        val (hashB64, saltB64) = hash(newPass, salt)
        save(u.copy(passHash = hashB64, salt = saltB64))
        return Result.success(Unit)
    }

    /** Reset password kiểu local – ghi đè mật khẩu. */
    fun resetPassword(newPass: String): Result<Unit> {
        val u = getUser() ?: return Result.failure(IllegalStateException("No account found"))
        val salt = randomSalt()
        val (hashB64, saltB64) = hash(newPass, salt)
        save(u.copy(passHash = hashB64, salt = saltB64))
        return Result.success(Unit)
    }

    /** Cập nhật hồ sơ: đổi username và/hoặc avatar. */
    fun updateProfile(newUsername: String, newAvatarUri: String? = null): Result<User> {
        val u = getUser() ?: return Result.failure(IllegalStateException("Not logged in"))
        val updated = u.copy(
            username = newUsername.trim().ifEmpty { u.username },
            avatarUri = newAvatarUri ?: u.avatarUri
        )
        save(updated)
        return Result.success(updated)
    }

    // ======== helpers ========

    private fun save(u: User) {
        prefs.edit()
            .putString(KEY_USERNAME, u.username)
            .putString(KEY_PASS_HASH, u.passHash)
            .putString(KEY_SALT, u.salt)
            .putString(KEY_AVATAR_URI, u.avatarUri)
            .apply()
    }

    private fun verify(password: String, saltB64: String, hashB64: String): Boolean {
        val salt = Base64.decode(saltB64, Base64.NO_WRAP)
        val (calc, _) = hash(password, salt)
        return timingSafeEquals(hashB64, calc)
    }

    private fun hash(password: String, salt: ByteArray): Pair<String, String> {
        val keySpec = PBEKeySpec(password.toCharArray(), salt, PBKDF2_ITERATIONS, KEY_LEN_BITS)
        val skf = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val key = skf.generateSecret(keySpec).encoded
        val hashB64 = Base64.encodeToString(key, Base64.NO_WRAP)
        val saltB64 = Base64.encodeToString(salt, Base64.NO_WRAP)
        return Pair(hashB64, saltB64)
    }

    private fun randomSalt(n: Int = 16): ByteArray {
        val buf = ByteArray(n)
        SecureRandom().nextBytes(buf)
        return buf
    }

    private fun timingSafeEquals(a: String, b: String): Boolean {
        if (a.length != b.length) return false
        var r = 0
        for (i in a.indices) r = r or (a[i].code xor b[i].code)
        return r == 0
    }

    companion object {
        private const val PREFS = "auth_local"
        private const val KEY_USERNAME = "user.username"
        private const val KEY_PASS_HASH = "user.passHash"
        private const val KEY_SALT = "user.salt"
        private const val KEY_AVATAR_URI = "user.avatarUri"
        private const val PBKDF2_ITERATIONS = 48_000
        private const val KEY_LEN_BITS = 256
    }
}

/** Plain data class, không @Serializable. */
data class User(
    val username: String,
    val passHash: String,
    val salt: String,
    val avatarUri: String? = null
)
