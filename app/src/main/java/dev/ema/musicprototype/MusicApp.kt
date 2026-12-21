package dev.ema.musicprototype

import android.app.Application
import dev.ema.musicprototype.app.AppGraph

/** Holds the app's services for the whole process, so folding or recreating the activity keeps them. */
class MusicApp : Application() {
    val graph: AppGraph by lazy { AppGraph(this) }
}
