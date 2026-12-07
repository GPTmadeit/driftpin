package com.gptmadeit.driftpin

import android.app.Application
import com.gptmadeit.driftpin.mock.MockEngine
import com.gptmadeit.driftpin.store.PlacesStore
import com.gptmadeit.driftpin.update.UpdateController
import com.gptmadeit.driftpin.update.Updater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class App : Application() {
    lateinit var engine: MockEngine
        private set
    lateinit var updates: UpdateController
        private set
    lateinit var places: PlacesStore
        private set

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        instance = this
        engine = MockEngine(this, scope)
        places = PlacesStore(this)
        updates = UpdateController(this, BuildConfig.VERSION_NAME, Updater.ASSET_PHONE)
    }

    companion object {
        lateinit var instance: App
            private set
    }
}
