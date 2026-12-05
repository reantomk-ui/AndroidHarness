package com.androidharness.app.data.env

object PathClassifier {
    enum class Region { APP_DATA, SYSTEM, OTHER }
    fun regionOf(path: String, internalDataRoot: String?, shellFallbackRoot: String?): Region = Region.APP_DATA
}
