// File: app/src/main/java/com/example/lhgo/FavoriteItem.kt
package com.example.lhgo

data class FavoriteItem(
    val itemId: String,      // Must match your database IDs
    val itemType: String,    // "story", "place", or "event"
    val title: String,       // Display text
    val imageUrl: String?    // URL or null
)