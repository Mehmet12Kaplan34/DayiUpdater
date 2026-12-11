package tr.dayi.updater

import android.app.Application

class UpdaterApp : Application() {
    override fun onCreate() {
        super.onCreate()
        if (UpdateWorker.isEnabled(this)) {
            UpdateWorker.schedule(this)
        }
    }
}
