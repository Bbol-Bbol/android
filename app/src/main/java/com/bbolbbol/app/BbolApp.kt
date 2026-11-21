package com.bbolbbol.app

import android.app.Application
import com.bbolbbol.app.data.TokenStore

class BbolApp : Application() {
    override fun onCreate() {
        super.onCreate()
        TokenStore.init(this)
    }
}
