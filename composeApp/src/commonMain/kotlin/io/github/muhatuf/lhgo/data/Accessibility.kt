package io.github.muhatuf.lhgo.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.muhatuf.lhgo.platform.LocalStore

/**
 * "Accessibilité" mode, remembered on the phone. When on, transit shows only
 * step-free stops and the guide puts confirmed wheelchair-accessible places
 * first. Data only confirms accessibility; it never claims the opposite.
 */
object Accessibility {
    var enabled by mutableStateOf(LocalStore.read("a11y") == "1")
        private set

    fun set(on: Boolean) {
        enabled = on
        LocalStore.write("a11y", if (on) "1" else "0")
    }
}
