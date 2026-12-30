# Smartwatch-phone-connection

**Reloj Ades**: app para Android 12 o superior que pasa las notificaciones elegidas (WhatsApp, Instagram, Gmail, TikTok y otras) a un reloj P25, de los que usan la app HryFine, por Bluetooth.

- Sin anuncios y sin permiso de internet.
- No toca el firmware ni las carátulas del reloj.
- Estado: probada con un reloj simulado. Falta confirmarla con el reloj real.

## Compilar

Necesita Java 17 o superior y, en Ubuntu, `aapt apksigner zipalign dalvik-exchange`. Como `android.jar` se usa `android-all` 14 de Robolectric (Maven Central).

```bash
echo 'tu-contraseña' > firma.pass
ANDROID_JAR=/ruta/android.jar ./compilar.sh
```

`firma.keystore` y `firma.pass` no se suben. Para actualizar una app ya instalada hay que usar la misma firma; si falta, se crea una nueva.

## Carpetas

- `src/`: código. `Proto.java` es el protocolo, `WatchService.java` la conexión, `Listener.java` las notificaciones y `MainActivity.java` la pantalla.
- `res/`: textos, colores e íconos.
- `test/`: pruebas. `ProtoTest` usa JUnit 4; `AppTest` usa Robolectric 4.14.1 con un reloj simulado.

## Créditos

Protocolo basado en [gs500-companion](https://github.com/MehdiAani/gs500-companion) (MIT, ver `LICENCIA-gs500-companion.txt`).
