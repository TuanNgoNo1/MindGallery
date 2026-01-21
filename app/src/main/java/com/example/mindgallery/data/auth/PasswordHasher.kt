package com.example.mindgallery.data.auth

import android.util.Base64
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

object PasswordHasher {
    private const val ITER = 12000
    private const val KEY_LEN = 256

    fun hash(password: CharArray, salt: ByteArray = randomSalt()): String {
        val skf = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA1")
        val spec = PBEKeySpec(password, salt, ITER, KEY_LEN)
        val bytes = skf.generateSecret(spec).encoded
        val s = Base64.encodeToString(salt, Base64.NO_WRAP)
        val h = Base64.encodeToString(bytes, Base64.NO_WRAP)
        return "$s:$h"
    }

    fun verify(password: CharArray, stored: String): Boolean {
        val parts = stored.split(":")
        if (parts.size != 2) return false
        val salt = Base64.decode(parts[0], Base64.NO_WRAP)
        val expect = parts[1]
        val calc = hash(password, salt).split(":")[1]
        return calc == expect
    }

    private fun randomSalt(): ByteArray {
        val salt = ByteArray(16)
        SecureRandom().nextBytes(salt)
        return salt
    }
}
