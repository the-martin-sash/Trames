package app.slipnet.util

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import androidx.annotation.StringRes
import java.util.Locale

/**
 * Trames: interface language chosen inside the app.
 *
 * "" follows the phone's language; "ru" or "en" forces one. The choice is kept in
 * plain SharedPreferences because it is needed synchronously, before Hilt and
 * DataStore are ready (Activity.attachBaseContext, Application.onCreate).
 *
 * UI text is read with [tr], which works in composables, view models, services
 * and widgets alike; the activity is recreated when the language changes.
 */
object AppLanguage {
    const val SYSTEM = ""
    const val RUSSIAN = "ru"
    const val ENGLISH = "en"

    private const val PREFS = "trames_language"
    private const val KEY = "language"

    @Volatile
    private var localized: Context? = null

    /** Call first thing in Application.onCreate. */
    fun init(app: Context) {
        val appContext = app.applicationContext ?: app
        localized = localize(appContext, get(appContext))
    }

    fun get(context: Context): String =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, SYSTEM) ?: SYSTEM

    /** Saves the choice and recreates [activity] so every screen picks it up. */
    fun set(activity: Activity, language: String) {
        val app = activity.applicationContext
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, language).commit()
        init(app)
        activity.recreate()
    }

    /** For Activity.attachBaseContext, so system-made views use the same language. */
    fun wrap(base: Context): Context = localize(base, get(base))

    fun context(): Context = checkNotNull(localized) { "AppLanguage.init() was not called" }

    private fun localize(base: Context, language: String): Context {
        if (language.isEmpty()) return base
        val locale = Locale.forLanguageTag(language)
        val config = Configuration(base.resources.configuration)
        config.setLocale(locale)
        config.setLayoutDirection(locale)
        return base.createConfigurationContext(config)
    }
}

/** A UI string in the app's interface language. Usable anywhere, not only in composables. */
fun tr(@StringRes id: Int, vararg args: Any?): String {
    val context = AppLanguage.context()
    return if (args.isEmpty()) context.getString(id) else context.getString(id, *args)
}

/** The Activity behind a Compose LocalContext, if any. */
fun Context.findActivity(): Activity? {
    var c: Context? = this
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}
