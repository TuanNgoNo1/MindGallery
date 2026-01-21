package com.example.mindgallery.data.auth

data class UserStore(
    val name: String,
    val email: String,
    val avatarUri: String? // String uri (nullable)
)
