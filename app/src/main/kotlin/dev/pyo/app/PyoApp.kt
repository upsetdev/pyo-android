package dev.pyo.app

import android.app.Application
import dev.pyo.app.data.Accounts

class PyoApp : Application() {
    lateinit var accounts: Accounts
        private set

    override fun onCreate() {
        super.onCreate()
        accounts = Accounts(this)
    }
}
