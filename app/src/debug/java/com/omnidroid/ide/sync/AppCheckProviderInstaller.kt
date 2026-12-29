package com.omnidroid.ide.sync

import android.content.Context
import android.content.Intent
import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory

internal fun installAppCheckProvider(context: Context, intent: Intent?, tag: String) {
    val debugToken = intent?.getStringExtra("FIREBASE_APPCHECK_DEBUG_TOKEN")
    if (!debugToken.isNullOrEmpty()) {
        val persistenceKey = FirebaseApp.getInstance().persistenceKey
        val prefs = context.getSharedPreferences(
            "com.google.firebase.appcheck.debug.store.$persistenceKey",
            Context.MODE_PRIVATE
        )
        prefs.edit()
            .putString("com.google.firebase.appcheck.debug.DEBUG_SECRET", debugToken)
            .commit()
        Log.d(tag, "App Check debug secret configured successfully.")
    } else {
        Log.w(tag, "No debug token found in Intent extra.")
    }
    FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
        DebugAppCheckProviderFactory.getInstance()
    )
    Log.d(tag, "DebugAppCheckProviderFactory installed.")
}
