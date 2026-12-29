package com.omnidroid.ide.sync

import android.content.Context
import android.content.Intent
import android.util.Log
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory

internal fun installAppCheckProvider(context: Context, intent: Intent?, tag: String) {
    val resId = context.resources.getIdentifier(
        "recaptcha_site_key",
        "string",
        context.packageName
    )
    if (resId != 0) {
        val siteKey = context.getString(resId)
        if (siteKey.isNotBlank()) {
            FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                RecaptchaAppCheckProviderFactory.getInstance(siteKey)
            )
            Log.d(tag, "RecaptchaAppCheckProviderFactory installed.")
        } else {
            Log.e(tag, "recaptcha_site_key resource string is blank.")
        }
    } else {
        Log.e(tag, "recaptcha_site_key string resource not found in package.")
    }
}
