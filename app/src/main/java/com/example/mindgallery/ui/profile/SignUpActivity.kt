package com.example.mindgallery.ui.profile

import android.content.Context
import android.content.Intent
import android.graphics.Outline
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.view.ViewOutlineProvider
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import coil.load
import com.example.mindgallery.R
import com.example.mindgallery.data.auth.UserRepository
import kotlinx.coroutines.launch

class SignUpActivity : AppCompatActivity() {
    private lateinit var repo: UserRepository
    private var pickedAvatar: Uri? = null

    private val pickImage = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            contentResolver.takePersistableUriPermission(
                uri, Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
            pickedAvatar = uri
            val ivPreview = findViewById<ImageView>(R.id.ivPreview)
            // Đảm bảo scaleType và outline provider đã được set
            ivPreview.scaleType = ImageView.ScaleType.CENTER_CROP
            // Dùng Coil để load ảnh và đảm bảo clip vào vòng tròn
            ivPreview.load(uri) {
                crossfade(true)
                placeholder(R.drawable.ic_person_128)
                error(R.drawable.ic_person_128)
            }
            // Đảm bảo ảnh được clip vào vòng tròn sau khi load
            ivPreview.post {
                ivPreview.outlineProvider = object : ViewOutlineProvider() {
                    override fun getOutline(view: View, outline: Outline) {
                        val size = view.width.coerceAtMost(view.height)
                        outline.setOval(0, 0, size, size)
                    }
                }
                ivPreview.clipToOutline = true
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_signup)
        title = getString(R.string.signup)

        repo = UserRepository(applicationContext)

        val ivPreview = findViewById<ImageView>(R.id.ivPreview)
        val etUser = findViewById<EditText>(R.id.etUser)
        val etPass = findViewById<EditText>(R.id.etPass)
        val etConfirm = findViewById<EditText>(R.id.etConfirm)
        val btnPickAvatar = findViewById<Button>(R.id.btnPickAvatar)
        val btnAction = findViewById<Button>(R.id.btnAction)
        val tvAlt = findViewById<TextView>(R.id.tvAlt) // "Already have an account?"
        
        // Set scaleType để ảnh fill vòng tròn
        ivPreview.scaleType = ImageView.ScaleType.CENTER_CROP
        
        // Set circular outline provider để clip ảnh vào vòng tròn - đợi view được measure
        ivPreview.post {
            ivPreview.outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) {
                    val size = view.width.coerceAtMost(view.height)
                    outline.setOval(0, 0, size, size)
                }
            }
            ivPreview.clipToOutline = true
        }

        // Chọn ảnh
        btnPickAvatar.setOnClickListener { pickImage.launch(arrayOf("image/*")) }

        // Đã có tài khoản -> về màn Log in
        tvAlt.setOnClickListener {
            startActivity(Intent(this, LoginActivity::class.java))
            finish()
        }

        // Đăng ký
        btnAction.apply {
            text = getString(R.string.signup)
            setOnClickListener {
                val username = etUser.text?.toString()?.trim().orEmpty()
                val password = etPass.text?.toString()?.trim().orEmpty()
                val confirm  = etConfirm.text?.toString()?.trim().orEmpty()

                if (username.isEmpty() || password.isEmpty() || confirm.isEmpty()) {
                    toast("Please fill in all fields"); return@setOnClickListener
                }
                if (password != confirm) {
                    toast(getString(R.string.password_not_match)); return@setOnClickListener
                }

                lifecycleScope.launch {
                    // Validate trước khi gọi repo
                    if (username.length < 3) {
                        toast("Username must be at least 3 characters")
                        return@launch
                    }
                    if (password.length < 4) {
                        toast("Password must be at least 4 characters")
                        return@launch
                    }
                    
                    val avatarUriString = pickedAvatar?.toString()
                    repo.signUp(username, password, avatarUriString)
                        .onSuccess {
                            // QUAN TRỌNG: lưu state đăng nhập để ProfileFragment đọc được
                            // Lưu cả hai format để đồng bộ với LoginActivity và EditProfileActivity
                            val editor = getSharedPreferences("auth_local", Context.MODE_PRIVATE).edit()
                            editor.putString("user.username", username)
                            editor.putString("username", username)
                            avatarUriString?.let { uri ->
                                editor.putString("user.avatarUri", uri)
                                editor.putString("avatar_uri", uri)
                            }
                            editor.apply()

                            toast("Sign up successful!")
                            setResult(RESULT_OK)
                            finish() // quay lại Profile -> onResume() -> updateUi()
                        }
                        .onFailure { e ->
                            val errorMessage = e.message ?: "Sign up failed"
                            android.util.Log.e("SignUpActivity", "Sign up error: $errorMessage", e)
                            toast(errorMessage)
                        }
                }
            }
        }
    }

    private fun toast(msg: String) =
        android.widget.Toast.makeText(this, msg, android.widget.Toast.LENGTH_SHORT).show()
}
