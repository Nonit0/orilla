# Orilla

![Doce vistas del widget: amanecer, día, atardecer, noche, lluvia, niebla, nieve y tormenta](vista.png)

Widget de Android con el tiempo en pixel art: un lago que cambia según la hora, el cielo y la fase de la luna. Datos de Open-Meteo, sin clave ni IA.

<img src="app.png" width="300" alt="La app: el lago a la hora elegida, las horas del día y un consejo de abrigo">

## Instalar

Descarga `orilla.apk` desde [Releases](https://github.com/Nonit0/orilla/releases/latest). Hace falta Android 8 o posterior.

- La primera vez, Android pide permiso para instalar apps desde el navegador.
- Play Protect puede ofrecer analizarla, porque no está en Google Play. Acepta el análisis y sigue.
- La app no lleva anuncios ni cuentas. La ubicación aproximada es opcional y solo se pide al pulsar «Usar mi ubicación».

En el widget, el paisaje abre la app, cada barra enseña su hora y el triángulo recorre el día entero. Sin elegir ciudad sale Madrid.

Puedes guardar hasta ocho sitios. En la app se pasa de uno a otro deslizando el paisaje; pasado el último sale un «+» para añadir otro. Cada widget puede enseñar uno distinto. Al tocar el nombre de la ciudad se ven todos juntos.

La app y el widget salen en el idioma del móvil: castellano o, con cualquier otro, inglés. Con el móvil en catalán, gallego, euskera o asturiano salen en castellano.

## Novedades en 1.8

- **Unidades y reloj**: elige `°C` / `°F`, `km/h` / `mph` y reloj `Auto` / `24 h` / `12 h` desde Ajustes (también se aplica al widget).
- **Más datos**: nuevas tarjetas de **Lluvia** (`mm`, probabilidad y acumulado diario con pluviómetro animado) y **Nubes** (`%`), además de **avisos próximos** (tormenta, lluvia, nieve, rachas fuertes, aire malo o UV muy alto).
- **Compartir y gestionar sitios**: botón para compartir el tiempo, opciones para **renombrar** y poner un sitio **primero**, reintento al tocar el paisaje sin conexión y punto de temperatura actual en la fila de hoy.
- **Seguridad y privacidad**: tráfico solo HTTPS (`network_security_config.xml`), límite de 2 MB en descargas de datos, verificación de host/firma en el actualizador, interruptor para desactivar la búsqueda automática de versiones y correcciones de fugas de ubicación/`PendingIntent`.

Detalle completo en [CHANGELOG.md](CHANGELOG.md).

## Actualizar

Al abrir la app, si hay versión nueva sale una ventana con un botón para actualizar. Se puede dejar para luego, callar esa versión o desactivar la comprobación automática en Ajustes. Android pide confirmar la instalación y, la primera vez, dejar que Orilla instale apps. Con Android 12 o posterior también puede instalarla sola: se activa en Ajustes, «Instalarlas solas», y hay que permitir una vez que Orilla instale apps. Play Protect puede pedir analizarla la primera vez que ve una versión; si se rechaza, la app no insiste y deja el botón. Para saber si hay versión nueva pregunta a GitHub, como mucho una vez por hora y solo al abrirla, o una vez al día si se instala sola; no manda ningún dato tuyo. Quien tenga la 1.5 debe instalar la 1.5.1 a mano.

## Compilar

- `./construir.sh` genera `build/orilla.apk` (sin Gradle; usa el SDK de `ANDROID_HOME` o `~/Android/Sdk`, autodetecta `build-tools`/`android.jar` y usa `python3` si no está `zip`).
- `Escena.java` dibuja el paisaje en Java puro. `java -cp build/pc Vista build/vista.png` saca una hoja con todos los cielos, sin emulador.
- `Tiempo.java` baja y lee los datos; `Opciones.java` guarda las unidades/preferencias; `Tarea.java` actualiza cada media hora; `Toque.java` responde a los toques; `Version.java` busca e instala versiones nuevas.
- Para publicar: subir `versionCode` y `versionName`, y crear un release `vX.Y` con el archivo `orilla.apk`. La app lee el número de la etiqueta.
- `clave.jks` y `clave.pass` no van al repo. Sin ellas no se puede actualizar la app instalada: hay que guardarlas.
- La letra es Soft Type, con licencia OFL (`LICENCIA-FUENTE.txt`).
