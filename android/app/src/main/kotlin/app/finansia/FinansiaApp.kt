package app.finansia

import android.app.Application
import app.finansia.imports.ImportEngine

class FinansiaApp : Application() {
    /** Shared by the listener, the background jobs and the screens. */
    val imports: ImportEngine by lazy { ImportEngine(this) }

    override fun onCreate() {
        super.onCreate()
        imports.start()
    }
}
