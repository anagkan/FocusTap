package com.focustap.app.data

data class BlockedApp(
    val packageName: String,
    val appName: String,
    val icon: android.graphics.drawable.Drawable? = null
)
