package com.example.lhgo

data class Story(
    var id: String = "",
    val title: String? = "",         // Now nullable
    val description: String? = "",   // Now nullable
    val imageUrls: List<String>? = null,
    val author: String? = "",        // Now nullable
    val timestamp: Long = System.currentTimeMillis(),
    val isCurated: Boolean = false
)