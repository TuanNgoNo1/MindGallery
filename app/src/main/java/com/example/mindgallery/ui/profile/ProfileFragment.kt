package com.example.mindgallery.ui.profile

import android.content.Context
import android.content.Intent
import android.graphics.Outline
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.view.ViewOutlineProvider
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import coil.load
import com.example.mindgallery.R
import com.example.mindgallery.data.auth.UserRepository
import kotlinx.coroutines.launch

class ProfileFragment : Fragment(R.layout.fragment_profile) {

    private lateinit var imgAvatar: ImageView
    private lateinit var tvUsername: TextView
    private lateinit var tvHello: TextView

    private lateinit var containerLoggedOut: View
    private lateinit var btnLogin: View
    private lateinit var btnSignup: View
    private lateinit var containerLoggedIn: View
    private lateinit var rowEdit: LinearLayout
    private lateinit var rowPwd: LinearLayout
    private lateinit var rowLogout: LinearLayout

    private val prefs by lazy {
        requireContext().getSharedPreferences("auth_local", Context.MODE_PRIVATE)
    }
    
    private val repo by lazy {
        UserRepository(requireContext().applicationContext)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        imgAvatar = view.findViewById(R.id.imgAvatar)
        tvHello = view.findViewById(R.id.tvHello)
        tvUsername = view.findViewById(R.id.tvUsername)
        
        // Set circular outline provider để clip ảnh vào vòng tròn
        imgAvatar.outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
                val size = view.width.coerceAtMost(view.height)
                outline.setOval(0, 0, size, size)
            }
        }
        imgAvatar.clipToOutline = true

        containerLoggedOut = view.findViewById(R.id.containerLoggedOut)
        btnLogin = view.findViewById(R.id.btnLogin)
        btnSignup = view.findViewById(R.id.btnSignup)

        containerLoggedIn = view.findViewById(R.id.containerLoggedIn)
        rowEdit = view.findViewById(R.id.rowEdit)
        rowPwd = view.findViewById(R.id.rowPwd)
        rowLogout = view.findViewById(R.id.rowLogout)

        // === Navigation actions ===
        btnLogin.setOnClickListener {
            startActivity(Intent(requireContext(), LoginActivity::class.java))
        }
        btnSignup.setOnClickListener {
            startActivity(Intent(requireContext(), SignUpActivity::class.java))
        }
        rowEdit.setOnClickListener {
            startActivity(Intent(requireContext(), EditProfileActivity::class.java))
        }
        rowPwd.setOnClickListener {
            startActivity(Intent(requireContext(), ChangePasswordActivity::class.java))
        }
        rowLogout.setOnClickListener {
            lifecycleScope.launch {
                logout()
                render()
            }
        }

        render()
    }

    override fun onResume() {
        super.onResume()
        render()
    }

    private fun render() {
        val (name, avatar) = readUserFromPrefs()
        val loggedIn = !name.isNullOrEmpty()

        containerLoggedOut.visibility = if (loggedIn) View.GONE else View.VISIBLE
        containerLoggedIn.visibility = if (loggedIn) View.VISIBLE else View.GONE

        // Load avatar với error handling - dùng Coil để tránh lag và crash
        if (!avatar.isNullOrEmpty()) {
            try {
                imgAvatar.load(Uri.parse(avatar)) {
                    crossfade(true)
                    placeholder(R.drawable.ic_person_128)
                    error(R.drawable.ic_person_128)
                }
                // Đảm bảo ảnh được clip vào vòng tròn
                imgAvatar.post {
                    imgAvatar.clipToOutline = true
                }
            } catch (e: Exception) {
                // Nếu parse URI lỗi, dùng default avatar
                imgAvatar.setImageResource(R.drawable.ic_person_128)
            }
        } else {
            imgAvatar.setImageResource(R.drawable.ic_person_128)
        }

        if (loggedIn) {
            tvHello.visibility = View.VISIBLE
            tvUsername.visibility = View.VISIBLE
            tvUsername.text = name
        } else {
            tvHello.visibility = View.GONE
            tvUsername.visibility = View.GONE
        }
    }

    private suspend fun logout() {
        // Xóa current user trong DataStore
        repo.signOut()
        
        // Xóa trong SharedPreferences
        prefs.edit()
            .remove("user.username")
            .remove("user.avatarUri")
            .remove("username")
            .remove("avatar_uri")
            .apply()
    }

    private fun readUserFromPrefs(): Pair<String?, String?> {
        val name = prefs.getString("user.username", null)
            ?: prefs.getString("username", null)
        val avatar = prefs.getString("user.avatarUri", null)
            ?: prefs.getString("avatar_uri", null)
        return Pair(name, avatar)
    }
}
