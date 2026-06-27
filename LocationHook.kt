package com.gpsinjector

import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XC_MethodReplacement
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers

/**
 * Instala todos los hooks relacionados con ubicación en el proceso objetivo.
 *
 * ─── ¿Por qué funciona sin el API de mock? ───────────────────────────────────
 *
 * Android marca una ubicación como "mock" en un solo punto: cuando
 * LocationManager.setTestProviderLocation() construye el objeto Location y
 * llama internamente a location.setIsFromMockProvider(true).
 *
 * Si interceptamos ANTES de que ese objeto llegue a la app (o si creamos
 * nuestro propio objeto Location desde cero), ese flag nunca se setea.
 * Xposed nos permite ejecutar código dentro del proceso de Grindr justo
 * cuando llama a getLastKnownLocation() o cuando su LocationListener recibe
 * onLocationChanged() — reemplazamos el objeto antes de que el código de
 * Grindr lo vea.
 *
 * ─── APIs cubiertas ──────────────────────────────────────────────────────────
 *
 *  1. LocationManager.getLastKnownLocation()          → retorno reemplazado
 *  2. LocationManager.requestLocationUpdates()        → listener wrapeado
 *  3. LocationManager.requestSingleUpdate()           → listener wrapeado
 *  4. Location.isFromMockProvider()                   → siempre false
 *  5. Location.isMock()           (Android 12+)       → siempre false
 *  6. LocationResult.getLastLocation()  (FLP/GMS)     → retorno reemplazado
 *  7. LocationResult.getLocations()     (FLP/GMS)     → lista reemplazada
 */
class LocationHook(private val classLoader: ClassLoader) {

    private val tag = "GPSInjector"

    fun install() {
        hookGetLastKnownLocation()
        hookRequestLocationUpdates4Args()
        hookRequestLocationUpdates5Args()
        hookRequestSingleUpdate()
        hookLocationIsMock()         // Doble seguridad: aunque por algún motivo
        hookLocationIsFromMock()     // llegue un Location con mock=true, lo forzamos a false
        hookFusedLocationResult()    // Google Play Services FLP
    }

    // ─────────────────────────────────────────────────────────────────────────
    // 1. LocationManager.getLastKnownLocation(String provider)
    //    Reemplazamos el retorno directamente.
    // ─────────────────────────────────────────────────────────────────────────
    private fun hookGetLastKnownLocation() {
        try {
            XposedHelpers.findAndHookMethod(
                LocationManager::class.java.name,
                classLoader,
                "getLastKnownLocation",
                String::class.java,
                object : XC_MethodReplacement() {
                    override fun replaceHookedMethod(param: MethodHookParam): Any? {
                        if (!ConfigStore.isEnabled()) return null // Pasa through
                        return FakeLocationFactory.create(ConfigStore.getLat(), ConfigStore.getLng())
                    }
                }
            )
            log("Hook getLastKnownLocation: OK")
        } catch (t: Throwable) {
            log("Hook getLastKnownLocation FAILED: ${t.message}")
        }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // 2. requestLocationUpdates(String, long, float, LocationListener)
    //    Wrapeamos el LocationListener: cuando recibe onLocationChanged()
    //    intercambiamos el Location real por el nuestro antes de que el
    //    código de Grindr lo vea.
    // ─────────────────────────────────────────────────────────────────────────
    private fun hookRequestLocationUpdates4Args() {
        try {
            XposedHelpers.findAndHookMethod(
                LocationManager::class.java.name,
                classLoader,
                "requestLocationUpdates",
                String::class.java,
                Long::class.javaPrimitiveType,
                Float::class.javaPrimitiveType,
                LocationListener::class.java,
                object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        param.args[3] = wrapListener(param.args[3] as LocationListener)
                    }
                }
            )
            log("Hook requestLocationUpdates(4): OK")
        } catch (t: Throwable) {
            log("Hook requestLocationUpdates(4) FAILED: ${t.message}")
        }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // 3. requestLocationUpdates(String, long, float, LocationListener, Looper)
    // ─────────────────────────────────────────────────────────────────────────
    private fun hookRequestLocationUpdates5Args() {
        try {
            XposedHelpers.findAndHookMethod(
                LocationManager::class.java.name,
                classLoader,
                "requestLocationUpdates",
                String::class.java,
                Long::class.javaPrimitiveType,
                Float::class.javaPrimitiveType,
                LocationListener::class.java,
                android.os.Looper::class.java,
                object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        param.args[3] = wrapListener(param.args[3] as LocationListener)
                    }
                }
            )
            log("Hook requestLocationUpdates(5): OK")
        } catch (t: Throwable) {
            log("Hook requestLocationUpdates(5) FAILED: ${t.message}")
        }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // 4. requestSingleUpdate(String, LocationListener, Looper)
    // ─────────────────────────────────────────────────────────────────────────
    private fun hookRequestSingleUpdate() {
        try {
            XposedHelpers.findAndHookMethod(
                LocationManager::class.java.name,
                classLoader,
                "requestSingleUpdate",
                String::class.java,
                LocationListener::class.java,
                android.os.Looper::class.java,
                object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        param.args[1] = wrapListener(param.args[1] as LocationListener)
                    }
                }
            )
            log("Hook requestSingleUpdate: OK")
        } catch (t: Throwable) {
            log("Hook requestSingleUpdate FAILED: ${t.message}")
        }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // 5 & 6. Location.isFromMockProvider() y Location.isMock()
    //   Capa de seguridad extra: si por alguna razón un Location con mock=true
    //   llega hasta aquí, lo forzamos a false.
    // ─────────────────────────────────────────────────────────────────────────
    private fun hookLocationIsFromMock() {
        try {
            XposedHelpers.findAndHookMethod(
                Location::class.java.name,
                classLoader,
                "isFromMockProvider",
                object : XC_MethodReplacement() {
                    override fun replaceHookedMethod(param: MethodHookParam) = false
                }
            )
            log("Hook isFromMockProvider: OK")
        } catch (t: Throwable) {
            log("Hook isFromMockProvider FAILED: ${t.message}")
        }
    }

    private fun hookLocationIsMock() {
        try {
            // isMock() existe desde Android 12 (API 31)
            XposedHelpers.findAndHookMethod(
                Location::class.java.name,
                classLoader,
                "isMock",
                object : XC_MethodReplacement() {
                    override fun replaceHookedMethod(param: MethodHookParam) = false
                }
            )
            log("Hook isMock (API 31+): OK")
        } catch (_: NoSuchMethodError) {
            log("Hook isMock: no existe en esta versión de Android (< API 31) — OK")
        } catch (t: Throwable) {
            log("Hook isMock FAILED: ${t.message}")
        }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // 7. Google Play Services — FusedLocationProvider
    //    Grindr probablemente usa FLP en vez de LocationManager directamente.
    //    FLP devuelve LocationResult; hookeamos sus métodos de extracción.
    // ─────────────────────────────────────────────────────────────────────────
    private fun hookFusedLocationResult() {
        val className = "com.google.android.gms.location.LocationResult"
        try {
            // getLastLocation() → el Location más reciente del batch
            XposedHelpers.findAndHookMethod(
                className,
                classLoader,
                "getLastLocation",
                object : XC_MethodReplacement() {
                    override fun replaceHookedMethod(param: MethodHookParam): Any? {
                        if (!ConfigStore.isEnabled()) return null
                        return FakeLocationFactory.create(ConfigStore.getLat(), ConfigStore.getLng())
                    }
                }
            )

            // getLocations() → la lista completa del batch
            XposedHelpers.findAndHookMethod(
                className,
                classLoader,
                "getLocations",
                object : XC_MethodReplacement() {
                    override fun replaceHookedMethod(param: MethodHookParam): Any {
                        if (!ConfigStore.isEnabled()) {
                            // Devolver lista vacía fuerza al sistema a seguir esperando
                            return emptyList<Location>()
                        }
                        return listOf(
                            FakeLocationFactory.create(ConfigStore.getLat(), ConfigStore.getLng())
                        )
                    }
                }
            )
            log("Hooks FusedLocationResult: OK")
        } catch (t: Throwable) {
            // FLP no siempre está cargado en el classloader del proceso objetivo.
            // Es normal que falle en algunos contextos; los hooks de LocationManager bastan.
            log("Hooks FusedLocationResult: clase no encontrada en este proceso (normal si app no usa FLP directamente)")
        }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Helper: wrapper de LocationListener
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * Devuelve un LocationListener anónimo que intercepta onLocationChanged():
     *  - Si el módulo está activo: entrega el Location falso al listener original.
     *  - Si está desactivado: deja pasar el Location real sin modificarlo.
     */
    private fun wrapListener(original: LocationListener): LocationListener {
        return object : LocationListener {
            override fun onLocationChanged(location: Location) {
                val delivery = if (ConfigStore.isEnabled()) {
                    FakeLocationFactory.sanitize(location, ConfigStore.getLat(), ConfigStore.getLng())
                } else {
                    location
                }
                original.onLocationChanged(delivery)
            }

            // Delegamos el resto de callbacks sin tocarlos
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {
                original.onStatusChanged(provider, status, extras)
            }
            override fun onProviderEnabled(provider: String) {
                original.onProviderEnabled(provider)
            }
            override fun onProviderDisabled(provider: String) {
                original.onProviderDisabled(provider)
            }
        }
    }

    private fun log(msg: String) = XposedBridge.log("[$tag] $msg")
}
