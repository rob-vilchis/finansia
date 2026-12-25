# Finansia para Android

App nativa en Kotlin y Compose. Usa la misma API que la web e importa los avisos de tus apps de banco (lo que antes hacía MacroDroid).

- `core/`: Kotlin sin Android. Cliente de la API, reglas de importación y cálculos (`Ledger`). Se prueba con `./gradlew :core:test`.
- `app/`: pantallas, listener de notificaciones, cola en disco y pruebas en emulador (`./gradlew :app:connectedDebugAndroidTest`).

## Importación

`BankNotificationListener` recibe los avisos, descarta todo lo que no venga de una app elegida o no mencione dinero, y lo guarda en `Outbox`. `ImportEngine` lo manda a `POST /api/notifications/ingest` con el token `fin_…`. Si no hay conexión se queda en la cola y `SendWorker` lo intenta después, con la hora original en `postedAt`. El texto se borra del teléfono en cuanto Finansia lo recibe.

## Compilar

GitHub Actions compila en cada push (`.github/workflows/android.yml`) y deja el último APK sin firmar en `refs/builds/android-apk` y las capturas de las pruebas en `refs/builds/android-screens`:

```
git fetch origin refs/builds/android-apk && git show FETCH_HEAD:app-release-unsigned.apk > app.apk
```

La llave de firma no está en este repo porque es público. Un APK firmado con otra llave no puede actualizar al que ya está instalado.
