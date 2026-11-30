package com.cardash

import android.app.Application
import com.cardash.data.messages.MessageAnnouncer
import com.cardash.data.obd.ObdRepository
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class CarDashApp : Application() {

    @Inject lateinit var obd: ObdRepository
    @Inject lateinit var messageAnnouncer: MessageAnnouncer

    override fun onCreate() {
        super.onCreate()
        // Servicios que reaccionan al coche aunque no haya ninguna pantalla abierta
        obd.start()
        messageAnnouncer.start()
    }
}
