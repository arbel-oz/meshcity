package com.citymesh.poc

import android.app.Application
import com.citymesh.poc.contract.AppGraph

/**
 * Application class. Builds the [AppGraph] once (manual DI, ARCHITECTURE §3).
 * The graph is wired in task C5; until then [graph] stays null.
 */
class MeshApp : Application() {
    /** The object graph, or null before it is built. */
    var graph: AppGraph? = null
        private set
}
