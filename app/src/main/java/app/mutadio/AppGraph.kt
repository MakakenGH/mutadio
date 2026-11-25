package app.mutadio

import android.content.Context

/**
 * Manual dependency graph for the single-module app. Later tasks add the
 * directory client, repositories and playback around this root.
 */
class AppGraph(context: Context) {

    val appContext: Context = context.applicationContext
}
