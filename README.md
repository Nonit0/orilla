# Orilla

![Doce vistas del widget: amanecer, día, atardecer, noche, lluvia, niebla, nieve y tormenta](vista.png)

Widget de Android con el tiempo en pixel art: un paisaje que cambia según la hora, el cielo y la fase de la luna. Datos de Open-Meteo, sin clave ni IA.

Hay cinco paisajes: lago, costa, ciudad, prado y desierto. Cada sitio coge el suyo, y se puede cambiar a mano.

![Los cinco paisajes de día, al atardecer, de noche, con lluvia y con nieve](parajes.png)

El widget va en tres tamaños y lleva la hora del móvil.

![Los tres tamaños del widget: 2×2 y 4×4 con la ciudad, 4×2 con el desierto](widgets.png)

Al tocarlo se abre la app, con el día por horas y un consejo de abrigo.

<p>
<img src="app.png" width="24%" alt="La app en Cádiz al atardecer, con el lago">
<img src="app-ciudad.png" width="24%" alt="La app en Madrid, con la ciudad">
<img src="app-desierto.png" width="24%" alt="La app en Merzouga, con el desierto">
<img src="app-prado.png" width="24%" alt="La app en Madrid con el prado, elegido a mano">
</p>

## Instalar

Descarga `orilla.apk` desde [Releases](https://github.com/Nonit0/orilla/releases/latest). Hace falta Android 8 o posterior.

- La primera vez, Android pide permiso para instalar apps desde el navegador.
- Play Protect puede ofrecer analizarla, porque no está en Google Play. Acepta el análisis y sigue.
- La app no lleva anuncios ni cuentas. La ubicación aproximada es opcional y solo se pide al pulsar «Usar mi ubicación».

En el widget, el paisaje abre la app, cada barra enseña su hora y el triángulo recorre el día entero. Sin elegir ciudad sale Madrid. Hay tres tamaños, 2×2, 4×2 y 4×4, y los tres se pueden estirar. El de 2×2 va sin barras. La hora del widget es la del móvil.

Las temperaturas salen en °C o en °F y el viento en km/h o en mph según el país del móvil; se cambia en «Sitios y ajustes». Allí se elige también el reloj de 24 o 12 horas; sin tocar nada, el que tenga puesto el móvil.

En la ciudad pasan coches y gente, en el prado pasta una cabra y por el desierto cruzan camellos. Cada sitio coge el suyo según tenga cerca mar o montañas, cuánta gente viva y lo que llueva; en «Sitios y ajustes» se puede poner otro a mano.

El sitio que añades con «Usar mi ubicación» va contigo: al abrir la app, si te has movido más de 6 km, cambia al lugar nuevo y a su paisaje.

Puedes guardar hasta ocho sitios. En la app se pasa de uno a otro deslizando el paisaje; pasado el último sale un «+» para añadir otro. Cada widget puede enseñar uno distinto. Al deslizar a otro sitio en la app cambia el widget desde el que se abrió, o el único que haya. Al tocar el nombre de la ciudad se ven todos juntos, y ahí se les puede cambiar el nombre («Casa», «Trabajo»).

Si en las próximas doce horas viene tormenta, nieve, lluvia o viento fuerte, o si el aire está mal, la app lo dice encima del día por horas. Con «Compartir el tiempo» se manda en texto a la app que elijas.

La app y el widget salen en el idioma del móvil: castellano o, con cualquier otro, inglés. Con el móvil en catalán, gallego, euskera o asturiano salen en castellano.

## Actualizar

Al abrir la app, si hay versión nueva sale una ventana con un botón para actualizar. Se puede dejar para luego o callar esa versión. Android pide confirmar la instalación y, la primera vez, dejar que Orilla instale apps. Con Android 12 o posterior también puede instalarla sola: se activa en Ajustes, «Instalarlas solas», y hay que permitir una vez que Orilla instale apps. Play Protect puede pedir analizarla la primera vez que ve una versión; si se rechaza, la app no insiste y deja el botón. Para saber si hay versión nueva pregunta a GitHub, como mucho una vez por hora y solo al abrirla, o una vez al día si se instala sola; no manda ningún dato tuyo. Quien tenga la 1.5 debe instalar la 1.5.1 a mano.

## Privacidad

Orilla no tiene servidor propio, cuentas, anuncios ni estadísticas. Los sitios y los ajustes se guardan solo en el móvil. Por internet sale esto, siempre por HTTPS:

- A [Open-Meteo](https://open-meteo.com/en/terms): las coordenadas de cada sitio, redondeadas a dos decimales (alrededor de 1 km), para la previsión y el aire. La primera vez también las usa para la altura del terreno de alrededor y la lluvia del último año, y manda el nombre del sitio para saber cuánta gente vive allí. Al cargar o actualizar el mapa de lluvia, manda una rejilla de 49 puntos (7×7, unos 200 × 200 km alrededor del sitio, también redondeados a dos decimales) para la previsión de las próximas 12 horas y, la primera vez por sitio, para la altura del terreno. Al buscar una ciudad, manda lo que escribes. El nombre que le pongas tú a un sitio no sale del móvil.
- Al servicio de mapas de Android (en la mayoría de móviles, el de Google): tu ubicación aproximada, solo si pulsas «Usar mi ubicación» o si ese sitio se mueve contigo, para saber cómo se llama el lugar.
- A GitHub: la pregunta de si hay versión nueva y su descarga.

Como en cualquier conexión, esos servicios ven la dirección IP del móvil.

## Compilar

- `./construir.sh` genera `build/orilla.apk` (sin Gradle; usa el SDK de `~/Android/Sdk`). Si no hay clave de firma, se para; `./construir.sh --clave-nueva` crea una para tus propias compilaciones, que no podrán actualizar la Orilla publicada.
- `Escena.java` dibuja el lago y lo común a todos, y `Paraje.java` los otros cuatro paisajes, en Java puro. `java -cp build/pc Parajes build/parajes.png` los saca todos. `java -cp build/pc Vista build/vista.png` saca una hoja con todos los cielos, sin emulador.
- `Tiempo.java` baja y lee los datos; `Tarea.java` actualiza cada media hora; `Toque.java` responde a los toques; `Version.java` busca e instala versiones nuevas.
- Para publicar: subir `versionCode` y `versionName`, y crear un release `vX.Y` con el archivo `orilla.apk`. La app lee el número de la etiqueta.
- `clave.jks` y `clave.pass` no van al repo. Sin ellas no se puede actualizar la app instalada: hay que guardarlas.

## Licencia

[MIT](LICENSE): puedes usar, cambiar y repartir el código, también en otro proyecto, siempre que conserves el aviso con el nombre de Nonit0. La letra es Soft Type y va aparte, con licencia OFL (`LICENCIA-FUENTE.txt`).

Los avisos, cambiar el nombre de los sitios, compartir el tiempo y varias comprobaciones al actualizar salen de las ideas de [@Javi-Quevedo](https://github.com/Javi-Quevedo) en el [PR #1](https://github.com/Nonit0/orilla/pull/1).
