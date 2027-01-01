package com.corollapro.tani

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class BaslatAlici : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        KayitServisi.baslat(c, i.action ?: "alici")
    }
}
