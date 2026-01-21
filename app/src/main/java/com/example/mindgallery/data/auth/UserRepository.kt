package com.example.mindgallery.data.auth

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.userDataStore by preferencesDataStore("user_store")

// Data class để lưu thông tin user
private data class StoredUser(
    val username: String,
    val passHash: String,
    val avatarUri: String? = null
) {
    fun toJson(): JSONObject {
        val json = JSONObject()
        json.put("username", username)
        json.put("passHash", passHash)
        if (avatarUri != null) {
            json.put("avatarUri", avatarUri)
        }
        return json
    }

    companion object {
        fun fromJson(json: JSONObject): StoredUser {
            return StoredUser(
                username = json.getString("username"),
                passHash = json.getString("passHash"),
                avatarUri = json.optString("avatarUri", null).takeIf { !it.isNullOrEmpty() }
            )
        }
    }
}

class UserRepository(private val app: Context) {

    object Keys {
        val USERS_JSON = stringPreferencesKey("users_json") // JSON array chứa tất cả users
        val CURRENT_USERNAME = stringPreferencesKey("current_username") // Username của user hiện tại đang đăng nhập
        // Legacy keys (giữ để backward compatibility và migration)
        val USERNAME = stringPreferencesKey("username")
        val PASSHASH = stringPreferencesKey("passhash")
        val AVATAR = stringPreferencesKey("avatarUri")
    }

    /** Helper methods để làm việc với danh sách users */
    private suspend fun getAllUsers(): List<StoredUser> {
        val data = app.userDataStore.data.first()
        val usersJsonStr = data[Keys.USERS_JSON]
        
        // Nếu chưa có users_json, kiểm tra legacy data và migrate
        if (usersJsonStr.isNullOrEmpty()) {
            return migrateLegacyData()
        }
        
        try {
            val jsonArray = JSONArray(usersJsonStr)
            val users = mutableListOf<StoredUser>()
            for (i in 0 until jsonArray.length()) {
                users.add(StoredUser.fromJson(jsonArray.getJSONObject(i)))
            }
            return users
        } catch (e: Exception) {
            android.util.Log.e("UserRepository", "Error parsing users JSON: ${e.message}", e)
            return emptyList()
        }
    }

    private suspend fun saveAllUsers(users: List<StoredUser>) {
        val jsonArray = JSONArray()
        users.forEach { user ->
            jsonArray.put(user.toJson())
        }
        app.userDataStore.edit {
            it[Keys.USERS_JSON] = jsonArray.toString()
        }
    }

    private suspend fun findUser(username: String): StoredUser? {
        val users = getAllUsers()
        return users.find { it.username.equals(username.trim(), ignoreCase = false) }
    }

    private suspend fun migrateLegacyData(): List<StoredUser> {
        val data = app.userDataStore.data.first()
        val legacyUsername = data[Keys.USERNAME]
        val legacyHash = data[Keys.PASSHASH]
        val legacyAvatar = data[Keys.AVATAR]
        
        // Nếu có legacy data, migrate sang format mới
        if (!legacyUsername.isNullOrEmpty() && !legacyHash.isNullOrEmpty()) {
            val user = StoredUser(
                username = legacyUsername,
                passHash = legacyHash,
                avatarUri = legacyAvatar
            )
            saveAllUsers(listOf(user))
            android.util.Log.d("UserRepository", "Migrated legacy user: $legacyUsername")
            return listOf(user)
        }
        
        return emptyList()
    }

    /** State */
    val usernameFlow: Flow<String?> =
        app.userDataStore.data.map { it[Keys.CURRENT_USERNAME] ?: it[Keys.USERNAME] }

    val avatarFlow: Flow<String?> =
        app.userDataStore.data.map { 
            val currentUsername = it[Keys.CURRENT_USERNAME] ?: it[Keys.USERNAME]
            if (currentUsername != null) {
                // Tìm avatar của user hiện tại
                try {
                    val usersJsonStr = it[Keys.USERS_JSON]
                    if (!usersJsonStr.isNullOrEmpty()) {
                        val jsonArray = JSONArray(usersJsonStr)
                        for (i in 0 until jsonArray.length()) {
                            val userJson = jsonArray.getJSONObject(i)
                            if (userJson.getString("username") == currentUsername) {
                                return@map userJson.optString("avatarUri", null).takeIf { uri -> !uri.isNullOrEmpty() }
                            }
                        }
                    }
                } catch (e: Exception) {
                    // Fallback to legacy
                }
                it[Keys.AVATAR]
            } else {
                it[Keys.AVATAR]
            }
        }

    suspend fun isSignedIn(): Boolean {
        val data = app.userDataStore.data.first()
        val currentUsername = data[Keys.CURRENT_USERNAME] ?: data[Keys.USERNAME]
        return currentUsername != null && findUser(currentUsername) != null
    }

    suspend fun getAvatarUri(): String? {
        val data = app.userDataStore.data.first()
        val currentUsername = data[Keys.CURRENT_USERNAME] ?: data[Keys.USERNAME]
        if (currentUsername != null) {
            val user = findUser(currentUsername)
            return user?.avatarUri
        }
        return data[Keys.AVATAR]
    }

    /** Actions */
    suspend fun signUp(username: String, password: String, avatarUri: String? = null): Result<Unit> {
        val trimmedUsername = username.trim()
        val trimmedPassword = password.trim()
        
        // Validate username
        if (trimmedUsername.isBlank()) {
            return Result.failure(IllegalArgumentException("Username cannot be empty"))
        }
        if (trimmedUsername.length < 3) {
            return Result.failure(IllegalArgumentException("Username must be at least 3 characters"))
        }
        
        // Validate password
        if (trimmedPassword.isEmpty()) {
            return Result.failure(IllegalArgumentException("Password cannot be empty"))
        }
        if (trimmedPassword.length < 4) {
            return Result.failure(IllegalArgumentException("Password must be at least 4 characters"))
        }
        
        // Kiểm tra username đã tồn tại chưa
        val existingUser = findUser(trimmedUsername)
        if (existingUser != null) {
            return Result.failure(IllegalArgumentException("Username already exists"))
        }
        
        // Tạo user mới
        val hash = PasswordHasher.hash(trimmedPassword.toCharArray())
        val newUser = StoredUser(
            username = trimmedUsername,
            passHash = hash,
            avatarUri = avatarUri
        )
        
        // Thêm vào danh sách users
        val users = getAllUsers().toMutableList()
        users.add(newUser)
        saveAllUsers(users)
        
        // Set làm current user
        app.userDataStore.edit {
            it[Keys.CURRENT_USERNAME] = trimmedUsername
        }
        
        android.util.Log.d("UserRepository", "Sign up successful for username: '$trimmedUsername'")
        return Result.success(Unit)
    }

    suspend fun login(username: String, password: String): Result<Unit> {
        val trimmedUsername = username.trim()
        val trimmedPassword = password.trim()
        
        // Tìm user trong danh sách
        val user = findUser(trimmedUsername)
        
        if (user == null) {
            android.util.Log.e("UserRepository", "Login failed: User not found: '$trimmedUsername'")
            return Result.failure(IllegalArgumentException("User not found. Please sign up first."))
        }
        
        // Verify password
        if (!PasswordHasher.verify(trimmedPassword.toCharArray(), user.passHash)) {
            android.util.Log.e("UserRepository", "Login failed: password mismatch for user: '$trimmedUsername'")
            return Result.failure(IllegalArgumentException("Wrong password"))
        }
        
        // Set làm current user
        app.userDataStore.edit {
            it[Keys.CURRENT_USERNAME] = trimmedUsername
        }
        
        android.util.Log.d("UserRepository", "Login successful for username: '$trimmedUsername'")
        return Result.success(Unit)
    }

    suspend fun changePassword(oldPass: String, newPass: String): Result<Unit> {
        val data = app.userDataStore.data.first()
        val currentUsername = data[Keys.CURRENT_USERNAME] ?: data[Keys.USERNAME]
            ?: return Result.failure(IllegalStateException("No account"))
        
        val user = findUser(currentUsername)
            ?: return Result.failure(IllegalStateException("User not found"))
        
        if (!PasswordHasher.verify(oldPass.toCharArray(), user.passHash)) {
            return Result.failure(IllegalArgumentException("Wrong password"))
        }
        
        if (newPass.length < 4) {
            return Result.failure(IllegalArgumentException("Password must be at least 4 characters"))
        }
        
        val newHash = PasswordHasher.hash(newPass.toCharArray())
        val updatedUser = user.copy(passHash = newHash)
        
        // Cập nhật trong danh sách
        val users = getAllUsers().toMutableList()
        val index = users.indexOfFirst { it.username == currentUsername }
        if (index >= 0) {
            users[index] = updatedUser
            saveAllUsers(users)
            return Result.success(Unit)
        }
        
        return Result.failure(IllegalStateException("User not found"))
    }

    suspend fun resetPassword(username: String, newPass: String): Result<Unit> {
        val user = findUser(username.trim())
            ?: return Result.failure(IllegalArgumentException("User not found"))
        
        if (newPass.length < 4) {
            return Result.failure(IllegalArgumentException("Password must be at least 4 characters"))
        }
        
        val newHash = PasswordHasher.hash(newPass.toCharArray())
        val updatedUser = user.copy(passHash = newHash)
        
        // Cập nhật trong danh sách
        val users = getAllUsers().toMutableList()
        val index = users.indexOfFirst { it.username == user.username }
        if (index >= 0) {
            users[index] = updatedUser
            saveAllUsers(users)
            return Result.success(Unit)
        }
        
        return Result.failure(IllegalStateException("User not found"))
    }

    suspend fun updateProfile(newUsername: String) {
        val data = app.userDataStore.data.first()
        val currentUsername = data[Keys.CURRENT_USERNAME] ?: data[Keys.USERNAME]
            ?: return
        
        val user = findUser(currentUsername) ?: return
        
        // Kiểm tra username mới đã tồn tại chưa (trừ chính user hiện tại)
        val trimmedNewUsername = newUsername.trim()
        if (trimmedNewUsername != currentUsername) {
            val existingUser = findUser(trimmedNewUsername)
            if (existingUser != null) {
                throw IllegalArgumentException("Username already exists")
            }
        }
        
        val updatedUser = user.copy(username = trimmedNewUsername)
        
        // Cập nhật trong danh sách
        val users = getAllUsers().toMutableList()
        val index = users.indexOfFirst { it.username == currentUsername }
        if (index >= 0) {
            users[index] = updatedUser
            saveAllUsers(users)
            
            // Cập nhật current username
            app.userDataStore.edit {
                it[Keys.CURRENT_USERNAME] = trimmedNewUsername
            }
        }
    }

    suspend fun setAvatar(uri: String) {
        val data = app.userDataStore.data.first()
        val currentUsername = data[Keys.CURRENT_USERNAME] ?: data[Keys.USERNAME]
            ?: return
        
        val user = findUser(currentUsername) ?: return
        val updatedUser = user.copy(avatarUri = uri)
        
        // Cập nhật trong danh sách
        val users = getAllUsers().toMutableList()
        val index = users.indexOfFirst { it.username == currentUsername }
        if (index >= 0) {
            users[index] = updatedUser
            saveAllUsers(users)
        }
    }

    suspend fun signOut() {
        // Xóa current username nhưng giữ dữ liệu users
        app.userDataStore.edit {
            it.remove(Keys.CURRENT_USERNAME)
        }
    }
}
