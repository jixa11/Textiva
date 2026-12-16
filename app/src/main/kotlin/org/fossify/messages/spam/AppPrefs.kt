package org.fossify.messages.spam

import android.app.NotificationManager
import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import java.util.Locale

/** Our own small settings: in-app language and SMS vibration pattern. */
object AppPrefs {
    private const val FILE = "sms_guard_prefs"
    private const val KEY_LANG = "app_lang"
    private const val KEY_VIB = "sms_vibration"

    /** Language codes: "" follows the phone. */
    val LANGS = listOf("", "fa", "en")

    fun lang(c: Context): String = c.getSharedPreferences(FILE, 0).getString(KEY_LANG, "fa") ?: "fa"

    /** True once the first-run inbox scan for old ads has been offered. */
    fun firstScanDone(c: Context) = c.getSharedPreferences(FILE, 0).getBoolean("first_scan_done", false)

    fun setFirstScanDone(c: Context) = c.getSharedPreferences(FILE, 0).edit().putBoolean("first_scan_done", true).apply()

    fun setLang(c: Context, v: String) = c.getSharedPreferences(FILE, 0).edit().putString(KEY_LANG, v).commit()

    fun wrap(base: Context): Context {
        val code = lang(base)
        if (code.isEmpty()) return base
        val locale = Locale.forLanguageTag(code)
        Locale.setDefault(locale)
        val conf = Configuration(base.resources.configuration)
        conf.setLocale(locale)
        conf.setLayoutDirection(locale)
        return ContextWrapper(base.createConfigurationContext(conf))
    }

    @Suppress("DEPRECATION")
    fun applyToResources(app: Context) {
        val code = lang(app)
        if (code.isEmpty()) return
        val locale = Locale.forLanguageTag(code)
        Locale.setDefault(locale)
        val conf = Configuration(app.resources.configuration)
        conf.setLocale(locale)
        conf.setLayoutDirection(locale)
        app.resources.updateConfiguration(conf, app.resources.displayMetrics)
    }

    /** Vibration patterns, chosen to feel different from the default single buzz other apps use. */
    val VIBRATIONS: List<Pair<String, LongArray?>> = listOf(
        "double" to longArrayOf(0, 180, 120, 180),
        "triple" to longArrayOf(0, 120, 90, 120, 90, 120),
        "long" to longArrayOf(0, 700),
        "heartbeat" to longArrayOf(0, 90, 80, 90, 450, 90, 80, 90),
        "default" to null,
        "off" to longArrayOf(0),
    )

    fun vibration(c: Context): String = c.getSharedPreferences(FILE, 0).getString(KEY_VIB, "double") ?: "double"

    fun setVibration(c: Context, v: String) {
        c.getSharedPreferences(FILE, 0).edit().putString(KEY_VIB, v).apply()
        // A channel's vibration can't change after creation, so each pattern gets its own channel.
        val nm = c.getSystemService(NotificationManager::class.java)
        nm.notificationChannels.filter { it.id == "fossify_messages" || it.id.startsWith("sms_vib_") }
            .forEach { nm.deleteNotificationChannel(it.id) }
    }

    fun smsChannelId(c: Context) = "sms_vib_" + vibration(c)

    fun vibrationPattern(c: Context): LongArray? = VIBRATIONS.firstOrNull { it.first == vibration(c) }?.second
}
