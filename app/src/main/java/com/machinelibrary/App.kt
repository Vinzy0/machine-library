package com.machinelibrary

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import com.machinelibrary.data.Repository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class App : Application() {
    val repository by lazy { Repository(this, CoroutineScope(SupervisorJob() + Dispatchers.Default)) }

    override fun onCreate() {
        super.onCreate()
        // Links saved offline get their title and picture as soon as there is a connection.
        getSystemService(ConnectivityManager::class.java).registerDefaultNetworkCallback(
            object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) = repository.retryPreviews()
            }
        )
    }
}

val Context.repository get() = (applicationContext as App).repository
