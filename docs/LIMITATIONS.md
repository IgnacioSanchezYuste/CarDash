# Limitaciones conocidas

## Pantalla dividida

- **El reparto de pantalla lo decide el sistema.** `FLAG_ACTIVITY_LAUNCH_ADJACENT` pide abrir Maps al lado, pero ninguna API pública fija el ancho de la ventana de otra app. Lo normal es 50/50, y puedes arrastrar el divisor para dejar CarDash en ~35 %. La interfaz se adapta al ancho real: por debajo de 600 dp usa un panel apilado y, por encima, dos columnas.
- **Va en una barra lateral, como en Android Auto**, porque en horizontal lo que falta es altura. La hora, la batería y el tiempo van en la barra. En pantalla dividida se ocultan, porque Android ya muestra su barra de estado.
- **Depende del fabricante.** En algunas capas `LAUNCH_ADJACENT` solo funciona si la app *ya* está en pantalla dividida. Al volver, CarDash lo detecta y muestra instrucciones y el botón **Restaurar vista**. Lo mismo pasa si deshaces la pantalla dividida.
- **Lado de cada app.** La primera vez Maps queda a la derecha. Para tenerlo a la izquierda, haz **doble toque en el divisor**; el sistema recuerda el orden (probado en un Nothing con Android 16). Forzarlo desde la app con `startActivities()` deja la pantalla dividida en un estado inconsistente, así que se descartó.
- **El horizontal forzado** se ignora en pantalla dividida y en tablets o plegables desplegados (política de Android 16+).

## Próximo giro (Maps y Waze)

- El formato de la notificación **no está documentado y cambia sin aviso**. El parser es tolerante (ES/EN): si no reconoce nada, oculta la tarjeta sin fallar. Waze se interpreta con el mismo parser, como mejor esfuerzo.
- El icono es el que publica Maps. Si falta, se deduce del texto y es menos preciso.
- Si desactivas las notificaciones de Maps, no hay próximo giro.

## Spotify

- **App Remote SDK 0.8.0** (en `app/libs`, no está en Maven) es Beta y se mantiene poco. Si una versión de Spotify lo rompe, la pestaña muestra el error y el resto de CarDash sigue funcionando.
- **Registro en el [Dashboard](https://developer.spotify.com/dashboard):**
  - Datos registrados: paquete `com.cardash`, SHA1 de la clave debug y redirección `cardash://spotify-callback`. El Client ID está en `SpotifyConfig`.
  - En modo desarrollo, solo pueden usar la app 5 cuentas añadidas en el Dashboard.
  - Si firmas con otra clave, añade su SHA1 en el Dashboard.
- **Requiere Premium.** Solo se pueden añadir **pistas** a la cola, no playlists ni álbumes.
- La búsqueda usa la Web API con el token del login. Si caduca, la app pide volver a conectar.
- Las órdenes `playFromUri` y `playFromSearch` de la sesión multimedia **no sirven**: Spotify las ignora. Su `MediaBrowserService` tampoco: lo rechaza a apps de fuera de su lista (comprobado).

## Multimedia

- Funciona con cualquier app que publique una `MediaSession`.
- Las carátulas solo aparecen si vienen en los metadatos o en una URI local. CarDash no descarga URL remotas, salvo las de Spotify, que sirve la propia app.
- En directos sin duración se muestra "En directo".

## Conducción y coche

- **El límite de velocidad** depende de lo que haya etiquetado en OpenStreetMap. Es orientativo.
- **OBD-II:** solo adaptadores ELM327 por Bluetooth clásico (SPP), no BLE. Solo lee, nunca borra averías. El consumo sale del PID 5E o se estima por el caudal de aire (MAF).
- **Las gasolineras** solo cubren España (datos del Ministerio).
- **No hay aviso de ZBE**: no hay una fuente abierta y fiable de las zonas.

## Sin probar en un dispositivo real

- La apertura automática al conectar el coche.
- El OBD-II con un adaptador real.
- Contestar llamadas desde CarDash.
- Los límites de velocidad y los viajes en marcha.
- La búsqueda por voz de Spotify.
- La vista estrecha en pantalla dividida.
