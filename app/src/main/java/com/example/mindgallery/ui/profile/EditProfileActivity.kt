package com.example.mindgallery.ui.profile

import android.app.Activity
import android.content.Context
import android.graphics.Outline
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.view.ViewOutlineProvider
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import coil.load
import com.example.mindgallery.R

class EditProfileActivity : AppCompatActivity() {

    private lateinit var ivPreview: ImageView
    private lateinit var etName: EditText
    private lateinit var btnPickAvatar: Button
    private lateinit var btnSave: Button

    private var pickedAvatar: Uri? = null

    private val pickImg = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            pickedAvatar = uri
            // Dùng Coil để load ảnh thay vì setImageURI để tránh lag và crash
            ivPreview.load(uri) {
                crossfade(true)
                placeholder(R.drawable.ic_person_128)
                error(R.drawable.ic_person_128)
            }
        }
    }

    private val prefs by lazy {
        getSharedPreferences("auth_local", Context.MODE_PRIVATE)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_edit_profile)

        ivPreview = findViewById(R.id.ivPreview)
        etName = findViewById(R.id.etName)
        btnPickAvatar = findViewById(R.id.btnPickAvatar)
        btnSave = findViewById(R.id.btnSave)
        
        // Set circular outline provider để clip ảnh vào vòng tròn
        ivPreview.outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
                val size = view.width.coerceAtMost(view.height)
                outline.setOval(0, 0, size, size)
            }
        }
        ivPreview.clipToOutline = true

        // Prefill - đọc từ cả hai format để tương thích
        val name = prefs.getString("user.username", null) ?: prefs.getString("username", "")
        etName.setText(name)
        
        val avatarUri = prefs.getString("user.avatarUri", null) ?: prefs.getString("avatar_uri", null)
        avatarUri?.let {
            try {
                // Dùng Coil để load ảnh thay vì setImageURI để tránh lag và crash
                ivPreview.load(Uri.parse(it)) {
                    crossfade(true)
                    placeholder(R.drawable.ic_person_128)
                    error(R.drawable.ic_person_128)
                }
            } catch (e: Exception) {
                // Nếu parse URI lỗi, giữ default image
                ivPreview.setImageResource(R.drawable.ic_person_128)
            }
        }

        btnPickAvatar.setOnClickListener { pickImg.launch("image/*") }

        btnSave.setOnClickListener {
            val name = etName.text?.toString()?.trim().orEmpty()
            if (name.isEmpty()) {
                Toast.makeText(this, R.string.username, Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            // Lưu cả hai format để đồng bộ với LoginActivity và SignUpActivity
            val editor = prefs.edit()
            editor.putString("user.username", name)
            editor.putString("username", name)
            
            pickedAvatar?.let { uri ->
                val avatarUriString = uri.toString()
                editor.putString("user.avatarUri", avatarUriString)
                editor.putString("avatar_uri", avatarUriString)
            }
            editor.apply()
            
            Toast.makeText(this, R.string.saved, Toast.LENGTH_SHORT).show()
            setResult(Activity.RESULT_OK)
            finish()
        }
    }
}
