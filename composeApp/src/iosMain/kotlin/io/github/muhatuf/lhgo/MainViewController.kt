package io.github.muhatuf.lhgo

import androidx.compose.ui.window.ComposeUIViewController
import platform.Foundation.NSProcessInfo
import platform.UIKit.UIViewController

fun MainViewController(): UIViewController {
    // The store screenshots launch the app with "-LHGO_START move" and the like.
    val args = NSProcessInfo.processInfo.arguments.map { it.toString() }
    val start = args.indexOf("-LHGO_START").takeIf { it >= 0 }?.let { args.getOrNull(it + 1) }
    return ComposeUIViewController { App(start) }
}
