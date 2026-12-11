package com.simats.focusflow

import android.app.Application
import android.util.Log
import coil.ImageLoader
import coil.ImageLoaderFactory
import com.google.firebase.FirebaseApp
import com.simats.focusflow.data.api.RetrofitClient
import com.simats.focusflow.data.repository.GrootChatRepository
import com.simats.focusflow.data.repository.ProductivityRepository
import com.simats.focusflow.data.sync.NetworkSyncManager
import com.simats.focusflow.service.NotificationHelper

class FocusFlowApplication : Application(), ImageLoaderFactory {
    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .okHttpClient(RetrofitClient.okHttpClient)
            .respectCacheHeaders(false)
            .build()
    }
    override fun onCreate() {
        super.onCreate()
        try {
            FirebaseApp.initializeApp(this)
        } catch (e: Exception) {
            Log.e("FocusFlowApplication", "FirebaseApp initialization failed: ${e.message}")
        }

        try {
            ProductivityRepository.init(this)
        } catch (e: Exception) {
            Log.e("FocusFlowApplication", "ProductivityRepository initialization failed: ${e.message}")
        }

        try {
            GrootChatRepository.init(this)
        } catch (e: Exception) {
            Log.e("FocusFlowApplication", "GrootChatRepository initialization failed: ${e.message}")
        }

        try {
            NetworkSyncManager.init(this)
        } catch (e: Exception) {
            Log.e("FocusFlowApplication", "NetworkSyncManager initialization failed: ${e.message}")
        }

        try {
            NotificationHelper.createNotificationChannels(this)
        } catch (e: Exception) {
            Log.e("FocusFlowApplication", "NotificationHelper initialization failed: ${e.message}")
        }

        try {
            com.simats.focusflow.data.session.FocusStatsStore.init(this)
        } catch (e: Exception) {
            Log.e("FocusFlowApplication", "FocusStatsStore initialization failed: ${e.message}")
        }
    }
}

