package com.example.mindgallery.ui.profile

import android.content.Context
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.example.mindgallery.R
import com.example.mindgallery.data.auth.UserRepository
import kotlinx.coroutines.launch

class ResetPasswordActivity : AppCompatActivity() {

    private lateinit var repo: UserRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_reset_password)

        title = getString(R.string.reset_password)

        repo = UserRepository(applicationContext)

        // BIND TRỰC TIẾP THEO ID TRONG activity_reset_password.xml
        val etUsername = findViewById<EditText>(R.id.etUsername)
        val etNew = findViewById<EditText>(R.id.etNew)
        val etConfirm = findViewById<EditText>(R.id.etConfirm)
        val btnSubmit = findViewById<Button>(R.id.btnSubmit)

        btnSubmit.setOnClickListener {
            val username = etUsername.text?.toString()?.trim().orEmpty()
            val newPass = etNew.text?.toString()?.trim().orEmpty()
            val confirm = etConfirm.text?.toString()?.trim().orEmpty()

            if (username.isEmpty() || newPass.isEmpty() || confirm.isEmpty()) {
                toast("Please fill in all fields")
                return@setOnClickListener
            }
            if (newPass != confirm) {
                toast(getString(R.string.password_not_match))
                return@setOnClickListener
            }

            // Reset password với username đúng
            lifecycleScope.launch {
                repo.resetPassword(username, newPass)
                    .onSuccess {
                        toast(getString(R.string.success))
                        finish() // quay lại Login
                    }
                    .onFailure { e ->
                        toast(e.message ?: "Reset password failed")
                    }
            }
        }
    }

    private fun toast(msg: String) =
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
}
