package io.github.pzwt4cc.sonora_android

import android.app.Application
import io.github.pzwt4cc.sonora_android.data.StorageKeyManager

class SonoraApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        StorageKeyManager.initialize(this)
    }
}
