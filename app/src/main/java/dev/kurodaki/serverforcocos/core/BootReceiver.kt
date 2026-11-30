package dev.kurodaki.serverforcocos.core

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** After an app update, nothing is restarted automatically (Android forbids background FGS starts);
 *  the server starts again as soon as the user opens the app or Acode sends sfc://start. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = Unit
}
