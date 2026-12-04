package io.github.muhatuf.lhgo

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import io.github.muhatuf.lhgo.platform.AndroidApp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AndroidApp.context = applicationContext
        enableEdgeToEdge()
        // `adb shell am start -n …/.MainActivity -e start move` opens another screen (store screenshots).
        setContent { App(start = intent?.getStringExtra("start")) }
    }
}
