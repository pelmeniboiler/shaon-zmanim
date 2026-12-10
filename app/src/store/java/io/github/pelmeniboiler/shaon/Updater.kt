package io.github.pelmeniboiler.shaon

import android.content.Context

/** The store build: the store updates the app, so it never looks for releases itself. */
object Updater {
    @Suppress("UNUSED_PARAMETER") fun check(c: Context, changed: () -> Unit) {}
    @Suppress("UNUSED_PARAMETER") fun waiting(c: Context): String? = null
    @Suppress("UNUSED_PARAMETER") fun install(c: Context, byUser: Boolean) {}
}
