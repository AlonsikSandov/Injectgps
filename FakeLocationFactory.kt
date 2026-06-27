package com.gpsinjector

import android.location.Location
import android.os.SystemClock
import kotlin.math.abs
import kotlin.random.Random

/**
 * Construye objetos Location "limpios" — creados directamente, sin pasar por
 * LocationManager.addTestProvider() ni ningún otro camino del API de mock location.
 *
 * La clave está aquí:
 *   - isFromMockProvider() devuelve false porque ese flag SOLO se pone a true
 *     cuando el objeto Location viene de un proveedor registrado vía addTestProvider().
 *   - Si creamos el objeto directamente con `Location("gps")`, el flag queda false.
 *   - Añadimos jitter (±0.5m de ruido) para que los valores no sean perfectamente
 *     repetibles, lo que haría más fácil detectar que son sintéticos.
 */
object FakeLocationFactory {

    private const val PROVIDER = "gps"   // Simula GPS real, no "network" ni "mock"
    private const val BASE_ACCURACY = 4.5f  // Metros. Un GPS decente da 3-6m en campo abierto.
    private const val BASE_ALTITUDE = 2240.0 // Ciudad de México: ~2240 msnm por defecto

    /**
     * Crea un Location con las coordenadas deseadas y metadata realista.
     *
     * @param lat  Latitud deseada
     * @param lng  Longitud deseada
     * @param addJitter  Si true, añade ruido gaussiano leve (~0.5m) para que
     *                   los updates consecutivos no sean idénticos (más natural).
     */
    fun create(lat: Double, lng: Double, addJitter: Boolean = true): Location {
        val jitterMeters = if (addJitter) 0.000005 else 0.0  // ~0.5m en grados

        val location = Location(PROVIDER)
        location.latitude  = lat + if (addJitter) Random.nextDouble(-jitterMeters, jitterMeters) else 0.0
        location.longitude = lng + if (addJitter) Random.nextDouble(-jitterMeters, jitterMeters) else 0.0

        // Accuracy: varía levemente para simular fluctuación real del receptor
        location.accuracy = BASE_ACCURACY + Random.nextFloat() * 1.5f

        // Altitude: también con leve variación
        location.altitude = BASE_ALTITUDE + Random.nextDouble(-0.3, 0.3)

        // Bearing y speed en 0: el dispositivo está quieto
        location.bearing = 0f
        location.speed   = 0f

        // Timestamps: OBLIGATORIO setear ambos o algunas apps rechazan el Location
        location.time = System.currentTimeMillis()
        location.elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos()

        // NO llamamos location.setIsFromMockProvider(true)   ← ese es el truco
        // NO llamamos location.setIsMock(true)               ← tampoco esto (Android 12+)
        // El objeto sale con ambos flags en false por defecto.

        return location
    }

    /**
     * Toma un Location existente (que puede venir de cualquier fuente, incluyendo
     * el proveedor mock estándar) y devuelve una copia con las coordenadas
     * reemplazadas y los flags de mock eliminados.
     *
     * Útil en los hooks de listener donde ya recibiste un Location del sistema.
     */
    fun sanitize(original: Location, lat: Double, lng: Double): Location {
        val clean = create(lat, lng)
        // Preservamos el bearing/speed original si el Location viene con movimiento
        if (original.hasBearing()) clean.bearing = original.bearing
        if (original.hasSpeed())   clean.speed   = original.speed
        return clean
    }
}
