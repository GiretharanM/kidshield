package com.example.kidshieldapp.data

data class User(
    val id: Long = -1,
    val name: String,
    val gender: String,
    val ageCategory: String,
    val faceEmbedding: FloatArray,
    val createdAt: String
)
