package com.example.mindgallery.ui.profile

import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.example.mindgallery.R
import com.example.mindgallery.data.auth.UserRepository
import kotlinx.coroutines.launch

class ChangePasswordActivity : AppCompatActivity() {
    private lateinit var repo: UserRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_change_password)
        title = getString(R.string.change_password)

        repo = UserRepository(applicationContext)

        val oldPass = findViewById<EditText>(R.id.etOld)
        val newPass = findViewById<EditText>(R.id.etNew)
        val confirmPass = findViewById<EditText>(R.id.etConfirm)
        val btnSubmit = findViewById<Button>(R.id.btnSubmit)

        btnSubmit.setOnClickListener {
            val old = oldPass.text.toString()
            val new = newPass.text.toString()
            val conf = confirmPass.text.toString()

            if (old.isEmpty() || new.isEmpty() || conf.isEmpty()) {
                Toast.makeText(this, getString(R.string.password), Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            
            if (new != conf) {
                Toast.makeText(this, getString(R.string.password_not_match), Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            lifecycleScope.launch {
                repo.changePassword(old, new)
                    .onSuccess {
                        Toast.makeText(this@ChangePasswordActivity, getString(R.string.success), Toast.LENGTH_SHORT).show()
                        finish()
                    }
                    .onFailure {
                        Toast.makeText(this@ChangePasswordActivity, it.message ?: "Error", Toast.LENGTH_SHORT).show()
                    }
            }
        }
    }
}
