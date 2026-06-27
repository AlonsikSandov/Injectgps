package com.gpsinjector

import android.content.Context
import de.robv.android.xposed.XSharedPreferences

/**
 * Punto único de acceso a la configuración.
 *
 * Dos contextos distintos necesitan leer/escribir esta config:
 *
 *   1. La UI (MainActivity): corre en el proceso normal de la app y puede
 *      usar SharedPreferences estándar.
 *
 *   2. El hook (LocationHook): corre DENTRO del proceso de la app objetivo
 *      (Grindr). No puede usar Context de nuestra app, pero XSharedPreferences
 *      lee directamente el archivo XML de preferencias de otro paquete.
 *
 * Nombre del archivo de prefs: "gps_config"
 * Paquete: "com.gpsinjector"
 */
object ConfigStore {

    const val PREFS_NAME    = "gps_config"
    const val KEY_ENABLED   = "enabled"
    const val KEY_LAT       = "lat"
    const val KEY_LNG       = "lng"
    const val KEY_JITTER    = "jitter"

    // ── Lectura desde el proceso de la app objetivo (hook) ──────────────────
    // XSharedPreferences es thread-safe y no requiere un Context.

    private var xprefs: XSharedPreferences? = null

    fun initForHook(packageName: String) {
        xprefs = XSharedPreferences(packageName, PREFS_NAME).also {
            it.makeWorldReadable()   // Necesario para que otro proceso pueda leerlo
            it.reload()
        }
    }

    fun isEnabled(): Boolean {
        xprefs?.reload()
        return xprefs?.getBoolean(KEY_ENABLED, false) ?: false
    }

    fun getLat(): Double = xprefs?.getFloat(KEY_LAT, 0f)?.toDouble() ?: 0.0
    fun getLng(): Double = xprefs?.getFloat(KEY_LNG, 0f)?.toDouble() ?: 0.0
    fun hasJitter(): Boolean = xprefs?.getBoolean(KEY_JITTER, true) ?: true

    // ── Escritura desde la UI (MainActivity) ────────────────────────────────

    fun save(context: Context, enabled: Boolean, lat: Double, lng: Double, jitter: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_WORLD_READABLE)
            .edit()
            .putBoolean(KEY_ENABLED, enabled)
            .putFloat(KEY_LAT, lat.toFloat())
            .putFloat(KEY_LNG, lng.toFloat())
            .putBoolean(KEY_JITTER, jitter)
            .apply()
    }

    fun read(context: Context): Triple<Boolean, Double, Double> {
        val p = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return Triple(
            p.getBoolean(KEY_ENABLED, false),
            p.getFloat(KEY_LAT, 0f).toDouble(),
            p.getFloat(KEY_LNG, 0f).toDouble()
        )
    }
}
