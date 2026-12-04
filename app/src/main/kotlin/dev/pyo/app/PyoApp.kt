package dev.pyo.app

import android.app.Application
import dev.pyo.app.data.Accounts
import dev.pyo.app.notify.createDeployChannel
import dev.pyo.app.notify.scheduleFailureChecks

class PyoApp : Application() {
    lateinit var accounts: Accounts
        private set

    override fun onCreate() {
        super.onCreate()
        accounts = Accounts(this)
        createDeployChannel(this)
        scheduleFailureChecks(this)
    }
}
