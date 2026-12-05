package com.androidharness.app.data.env

import android.content.Context

sealed class ShellAccessProvider(
    val packageName: String,
    val label: String,
) {
    object None : ShellAccessProvider("", "None")

    companion object {
        val entries: List<ShellAccessProvider> = listOf(None)
    }
}
