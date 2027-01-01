package com.corollapro.tani

import android.app.Application

class TaniUygulamasi : Application() {
    lateinit var gitHub: GitHub
        private set

    override fun onCreate() {
        super.onCreate()
        Kayitci.kur(this)
        Durum.yukle(this)
        gitHub = GitHub(BuildConfig.GITHUB_ISTEMCI, BuildConfig.KAYIT_DEPOSU, GuvenliDepo(this))
        val eski = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            runCatching { Guvence.cokme(this) }
            runCatching {
                Kayitci.metinDosyasi("cokme.txt", "surum=${BuildConfig.VERSION_NAME} is=${t.name}\n" + Maske.metin(e.stackTraceToString()))
            }
            eski?.uncaughtException(t, e)
        }
    }
}
