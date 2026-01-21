package com.example.mindgallery.ui.profile

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.example.mindgallery.R
import com.example.mindgallery.data.auth.UserRepository
import kotlinx.coroutines.launch

class LoginActivity : AppCompatActivity() {

    private lateinit var repo: UserRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_login)
        title = getString(R.string.login)

        repo = UserRepository(applicationContext)

        val etUser = findViewById<EditText>(R.id.etUser)
        val etPass = findViewById<EditText>(R.id.etPass)
        val btnAction = findViewById<Button>(R.id.btnAction)
        val tvForgot = findViewById<TextView>(R.id.tvForgot)
        val tvAlt = findViewById<TextView>(R.id.tvAlt)

        btnAction.text = getString(R.string.login)

        btnAction.setOnClickListener {
            val u = etUser.text.toString().trim()
            val p = etPass.text.toString().trim()
            if (u.isEmpty() || p.isEmpty()) {
                Toast.makeText(this, R.string.password, Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            lifecycleScope.launch {
                // Debug logging
                android.util.Log.d("LoginActivity", "Login attempt - Username: '$u', Password length: ${p.length}")
                
                repo.login(u, p)
                    .onSuccess {
                        // LƯU TRẠNG THÁI ĐĂNG NHẬP Ở ĐÂY
                        // Load avatar từ DataStore nếu có
                        val avatarUri = repo.getAvatarUri()
                        
                        android.util.Log.d("LoginActivity", "Login successful - Saving username: '$u'")
                        
                        // Lưu cả hai format để đồng bộ với EditProfileActivity và SignUpActivity
                        val prefs = getSharedPreferences("auth_local", Context.MODE_PRIVATE)
                        val editor = prefs.edit()
                        editor.putString("user.username", u)
                        editor.putString("username", u)
                        // Lưu avatar nếu có
                        avatarUri?.let { uri ->
                            editor.putString("user.avatarUri", uri)
                            editor.putString("avatar_uri", uri)
                        }
                        editor.apply()

                        Toast.makeText(this@LoginActivity, R.string.success, Toast.LENGTH_SHORT).show()
                        setResult(RESULT_OK) // nếu dùng ActivityResult thì render ngay khi nhận kết quả
                        finish()             // quay lại Profile -> onResume() -> render()
                    }
                    .onFailure { e ->
                        android.util.Log.e("LoginActivity", "Login failed: ${e.message}", e)
                        Toast.makeText(this@LoginActivity, e.message ?: "Error", Toast.LENGTH_SHORT).show()
                    }
            }
        }

        tvForgot.setOnClickListener {
            startActivity(Intent(this, ResetPasswordActivity::class.java))
        }

        tvAlt.setOnClickListener {
            startActivity(Intent(this, SignUpActivity::class.java))
        }
    }
}
