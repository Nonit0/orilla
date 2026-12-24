# Changelog

## 1.8

### Seguridad y privacidad
- Añadido `res/xml/network_security_config.xml` con `cleartextTrafficPermitted="false"`.
- `Tiempo.baja()` ahora exige HTTPS, controla redirecciones manualmente (máx. 5 saltos) y limita las respuestas a 2 MB para evitar OOM/DoS.
- `Version.java` valida el formato exacto de la redirección de GitHub (`/releases/tag/v...`), restringe descargas a HTTPS y hosts de GitHub (`github.com` / `*.githubusercontent.com`), comprueba coincidencia de firma (`mismaFirma()`) antes de abrir `PackageInstaller`, protege `compara()` frente a desbordamientos y marca variables compartidas como `volatile`.
- Opción en Ajustes para desactivar la comprobación automática de versiones nuevas.
- Validación de `lat`/`lon`, sanitización y límite de longitud en búsqueda y nombres de sitios, y validación de `sitio` en `Inicio.delWidget()`.

### Correcciones
- Eliminada colisión de `requestCode` en `PendingIntent` al superar 9 sitios (`Widget.java` y `Ajustes.java`).
- Corregida fuga de `LocationListener` en `Ajustes.onPause()` / `onDestroy()`.
- Comprobaciones `isDestroyed() || isFinishing()` en callbacks de hilos secundarios en `Inicio` y `Ajustes`.
- Limpieza de `elegidaEn` y `fallo` al cambiar las coordenadas de un sitio.
- Corregida cadena fija `" grados, "` en `Paisaje.java` para respetar el idioma.
- Protección ante datos corruptos en `Sitio.todos()` y `d` fuera de rango en `Inicio.comparte()`.

### Nuevas funciones y mejoras
- Preferencias en Ajustes (`Opciones.java`): unidades **°C / °F**, viento **km/h / mph** (con lluvia en `mm`/`in` y visibilidad en `km`/`mi`) y formato de reloj **Auto / 24 h / 12 h**, reflejadas también en el widget.
- Dos nuevas tarjetas de detalle en `Inicio` con medidores pixel art en `Dibujo.java`: **Lluvia** (pluviómetro animado, `mm` y acumulado diario) y **Nubes** (medidor de nubosidad `%`).
- Banner de avisos próximos (`Consejo.aviso()`) para tormenta, lluvia, nieve, rachas fuertes (≥ 60 km/h), mal aire o UV muy alto.
- Botón **Compartir el tiempo** (`ACTION_SEND`, sin permisos extra).
- Gestión de sitios mejorada: **Renombrar** (diálogo pixel art) y **Primero** (mover al primer puesto).
- Lluvia reactiva a la velocidad del viento en `Escena.java`, punto de temperatura actual en la fila de hoy (`Dibujo.tramo`), `mm` en la tira horaria y toque en el paisaje para reintentar sin conexión.
- `construir.sh` autodetecta `build-tools`/`android.jar` y usa `python3` si `zip` no está disponible.
