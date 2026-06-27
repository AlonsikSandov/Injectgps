package com.gpsinjector

import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import android.widget.*
import androidx.appcompat.app.AppCompatActivity

/**
 * UI del módulo. Permite al usuario:
 *  - Introducir latitud y longitud manualmente
 *  - Pegar coordenadas desde el portapapeles (formato "lat, lng")
 *  - Activar/desactivar el módulo
 *  - Ver el estado actual
 *
 * Los cambios se guardan en SharedPreferences con MODE_WORLD_READABLE para
 * que XSharedPreferences pueda leerlos desde el proceso de la app objetivo.
 */
class MainActivity : AppCompatActivity() {

    private lateinit var switchEnabled: Switch
    private lateinit var etLat: EditText
    private lateinit var etLng: EditText
    private lateinit var switchJitter: Switch
    private lateinit var btnSave: Button
    private lateinit var btnPaste: Button
    private lateinit var tvStatus: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        bindViews()
        loadConfig()
        setupListeners()
        updateStatusText()
    }

    private fun bindViews() {
        switchEnabled = findViewById(R.id.switchEnabled)
        etLat         = findViewById(R.id.etLat)
        etLng         = findViewById(R.id.etLng)
        switchJitter  = findViewById(R.id.switchJitter)
        btnSave       = findViewById(R.id.btnSave)
        btnPaste      = findViewById(R.id.btnPaste)
        tvStatus      = findViewById(R.id.tvStatus)
    }

    private fun loadConfig() {
        val (enabled, lat, lng) = ConfigStore.read(this)
        switchEnabled.isChecked = enabled
        if (lat != 0.0) etLat.setText(lat.toString())
        if (lng != 0.0) etLng.setText(lng.toString())
    }

    private fun setupListeners() {

        // Guardar y aplicar
        btnSave.setOnClickListener {
            val latStr = etLat.text.toString().trim()
            val lngStr = etLng.text.toString().trim()

            if (latStr.isEmpty() || lngStr.isEmpty()) {
                toast("Introduce latitud y longitud")
                return@setOnClickListener
            }

            val lat = latStr.toDoubleOrNull()
            val lng = lngStr.toDoubleOrNull()

            if (lat == null || lng == null) {
                toast("Formato inválido. Usa números decimales, ej: 19.4326, -99.1332")
                return@setOnClickListener
            }

            if (lat < -90 || lat > 90) { toast("Latitud debe estar entre -90 y 90"); return@setOnClickListener }
            if (lng < -180 || lng > 180) { toast("Longitud debe estar entre -180 y 180"); return@setOnClickListener }

            ConfigStore.save(
                context = this,
                enabled = switchEnabled.isChecked,
                lat     = lat,
                lng     = lng,
                jitter  = switchJitter.isChecked
            )

            updateStatusText()
            toast(if (switchEnabled.isChecked) "✓ GPS falso activo en ($lat, $lng)" else "Módulo desactivado")
        }

        // Pegar desde portapapeles (acepta "lat, lng" o "lat lng")
        btnPaste.setOnClickListener {
            val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            val text = clipboard.primaryClip?.getItemAt(0)?.text?.toString() ?: ""
            parseCoordinates(text)?.let { (lat, lng) ->
                etLat.setText(lat.toString())
                etLng.setText(lng.toString())
                toast("Coordenadas pegadas: $lat, $lng")
            } ?: toast("No se reconoció el formato. Copia algo como: 19.4326, -99.1332")
        }

        switchEnabled.setOnCheckedChangeListener { _, _ -> updateStatusText() }
    }

    private fun updateStatusText() {
        val (enabled, lat, lng) = ConfigStore.read(this)
        tvStatus.text = if (enabled) {
            "🟢 ACTIVO\nUbicación falsa: $lat, $lng"
        } else {
            "⭕ INACTIVO\nLas apps ven tu ubicación real"
        }
    }

    /**
     * Parsea texto con coordenadas en formatos comunes:
     *   "19.4326, -99.1332"
     *   "19.4326 -99.1332"
     *   "19.4326,-99.1332"
     */
    private fun parseCoordinates(text: String): Pair<Double, Double>? {
        val parts = text.trim()
            .replace(",", " ")
            .split(Regex("\\s+"))
            .filter { it.isNotEmpty() }

        if (parts.size < 2) return null
        val lat = parts[0].toDoubleOrNull() ?: return null
        val lng = parts[1].toDoubleOrNull() ?: return null
        if (lat < -90 || lat > 90 || lng < -180 || lng > 180) return null
        return Pair(lat, lng)
    }

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
}
