package com.gpsinjector

import de.robv.android.xposed.IXposedHookLoadPackage
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.callbacks.XC_LoadPackage

/**
 * Punto de entrada del módulo Xposed.
 *
 * El framework (LSPosed o LSPatch) llama a handleLoadPackage() cada vez que
 * se carga un proceso de app. Aquí decidimos si ese proceso nos interesa y,
 * si es así, instalamos los hooks de location.
 *
 * El archivo assets/xposed_init apunta a esta clase.
 */
class XposedEntry : IXposedHookLoadPackage {

    override fun handleLoadPackage(lpparam: XC_LoadPackage.LoadPackageParam) {

        // Nunca nos hookeamos a nosotros mismos
        if (lpparam.packageName == "com.gpsinjector") return

        // Inicializar ConfigStore con el nombre de nuestro paquete para que
        // XSharedPreferences sepa dónde leer el archivo de prefs
        ConfigStore.initForHook("com.gpsinjector")

        if (!ConfigStore.isEnabled()) return

        XposedBridge.log("[GPSInjector] Hooking ${lpparam.packageName}")
        LocationHook(lpparam.classLoader).install()
    }
}
