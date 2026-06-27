# GPS Injector — módulo Xposed sin mock location

Inyecta coordenadas GPS directamente en el proceso de cualquier app sin:
- Usar el API de mock location de Android
- Requerir root
- Activar ningún permiso de `ACCESS_MOCK_LOCATION`

---

## Cómo funciona

Android solo marca un objeto `Location` como "mock" cuando pasa por
`LocationManager.addTestProvider()` → `setTestProviderLocation()`.

Este módulo hookea `LocationManager.getLastKnownLocation()` y los
callbacks `onLocationChanged()` usando Xposed, y entrega objetos
`Location` creados desde cero (`Location("gps")`).

Esos objetos tienen `isFromMockProvider() = false` por defecto porque
**nunca pasaron por el camino del mock provider**. Grindr (y otras apps)
reciben lo que parece GPS real.

---

## Opción A — Sin root (LSPatch)

### Requisitos
- Java instalado en la PC (`java -version`)
- LSPatch manager APK: https://github.com/JingMatrix/LSPatch/releases
- APK de Grindr (de APKMirror o APKPure)
- Este módulo compilado como `gpsinjector.apk`

### Pasos

**1. Compilar el módulo**
```bash
cd GPSInjector
./gradlew assembleDebug
# APK generado en: app/build/outputs/apk/debug/app-debug.apk
```

**2. Parchear el APK de Grindr con LSPatch**
```bash
# Descargar lspatch.jar desde GitHub de JingMatrix
java -jar lspatch.jar grindr.apk -m app-debug.apk -l 2
```
Esto genera `grindr-lspatched.apk`.

**3. Instalar**
```bash
# Primero desinstalar Grindr original
adb uninstall com.grindrapp.android

# Instalar el parcheado
adb install grindr-lspatched.apk

# Instalar también la UI del módulo
adb install app-debug.apk
```

**4. Configurar coordenadas**
- Abrir "GPS Injector" → ingresar lat/lng → activar → Guardar
- Abrir Grindr — verá las coordenadas configuradas

> **Nota sobre Google Login:** LSPatch cambia la firma del APK.
> Workaround: instalar Grindr original → iniciar sesión → desinstalar →
> instalar parcheado → abrir en < 10 minutos → login funcionará.

---

## Opción B — Con root (LSPosed)

1. Instalar Magisk + LSPosed (fork JingMatrix)
2. Instalar `app-debug.apk` como módulo
3. En LSPosed: activar el módulo, scope = Grindr
4. Reiniciar → configurar coordenadas en la UI → abrir Grindr

---

## Ejemplos de coordenadas

| Ciudad        | Latitud   | Longitud   |
|---------------|-----------|------------|
| Ciudad de México | 19.4326 | -99.1332 |
| Madrid        | 40.4168   | -3.7038    |
| NYC           | 40.7128   | -74.0060   |
| Buenos Aires  | -34.6037  | -58.3816   |
| Tokyo         | 35.6762   | 139.6503   |

También puedes copiar coordenadas directamente de Google Maps
(clic derecho sobre el mapa → "¿Qué hay aquí?") y pegarlas con
el botón de la UI.

---

## Notas técnicas

- `FakeLocationFactory` crea el `Location` con provider `"gps"` y
  nunca llama `setIsFromMockProvider(true)` — el flag queda `false`.
- Hooks cubiertos: `getLastKnownLocation`, `requestLocationUpdates`
  (todas las sobrecargas), `requestSingleUpdate`, `Location.isMock()`,
  `Location.isFromMockProvider()`, y `LocationResult.getLastLocation()`
  (Fused Location Provider de Google).
- El jitter (±0.5m) hace que los updates consecutivos no sean idénticos,
  lo que sería una señal obvia de coordenadas sintéticas.
