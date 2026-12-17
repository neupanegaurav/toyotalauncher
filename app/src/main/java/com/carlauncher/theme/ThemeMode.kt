package com.carlauncher.theme

enum class ThemeMode(val key: String) {
    AUTO_HEADLIGHTS("auto_headlights"),
    AUTO_SUN("auto_sun"),
    DAY("day"),
    NIGHT("night");

    companion object {
        fun from(key: String?) = entries.firstOrNull { it.key == key } ?: AUTO_HEADLIGHTS
    }
}
