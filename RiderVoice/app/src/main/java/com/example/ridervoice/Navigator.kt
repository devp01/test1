package com.example.ridervoice

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log

/** Opens turn-by-turn navigation in Google Maps or Waze. Free, no API key needed. */
object Navigator {
    fun googleMaps(ctx: Context, query: String) {
        val nav = Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=${Uri.encode(query)}&mode=d"))
            .setPackage("com.google.android.apps.maps")
        launch(ctx, nav, Uri.parse("https://www.google.com/maps/dir/?api=1&destination=${Uri.encode(query)}&travelmode=driving"))
    }

    fun waze(ctx: Context, query: String) {
        val nav = Intent(Intent.ACTION_VIEW, Uri.parse("waze://?q=${Uri.encode(query)}&navigate=yes"))
        launch(ctx, nav, Uri.parse("https://waze.com/ul?q=${Uri.encode(query)}&navigate=yes"))
    }

    private fun launch(ctx: Context, primary: Intent, fallback: Uri) {
        try {
            ctx.startActivity(primary.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: ActivityNotFoundException) {
            try {
                ctx.startActivity(Intent(Intent.ACTION_VIEW, fallback).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (e2: Exception) {
                Log.w("RiderVoice", "Could not open navigation", e2)
            }
        }
    }
}
