package br.com.dnetflix

import android.app.Application

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        Store.app = this
    }
}
