# Permisos y privacidad

Lo que CarDash lee de notificaciones, mensajes y sesiones multimedia **no sale del teléfono ni se guarda en disco**. En disco solo quedan los ajustes, el diario de viajes y el último aparcamiento (DataStore, privado de la app).

## Permisos

Todos son opcionales salvo el acceso a notificaciones, que es la base de la app. Si falta un permiso, su función se oculta o explica cómo activarla. Se conceden en **Coche → Ajustes → Permisos**.

| Permiso | Para qué |
|---|---|
| **Acceso a notificaciones** (se concede en Ajustes) | Ver y controlar lo que suena en *cualquier* app (`MediaSessionManager`) y leer el próximo giro de Maps y Waze, los mensajes y las llamadas |
| Ubicación (precisa) | Velocímetro, límite de velocidad, aparcamiento, tiempo, gasolineras y modo noche. Solo con la app visible, nunca en segundo plano |
| Bluetooth (`BLUETOOTH_CONNECT`) | Detectar el coche y hablar con el adaptador OBD-II |
| Notificaciones | El aviso de respaldo "Abrir CarDash" cuando Android no deja abrirla sola |
| Acceso a No molestar | Activar No molestar mientras conduces (opcional) |
| Llamar, estado del teléfono, contestar llamadas | Favoritos, llamada entrante y colgar |
| Enviar SMS | Compartir la hora de llegada (si no se concede, se abre la app de SMS) |
| Calendario | Próximo evento con dirección |
| Internet | Spotify, límites de velocidad, tiempo y gasolineras |

## Servicios de red

Ninguno necesita una cuenta, salvo Spotify.

| Servicio | Qué recibe | Para qué |
|---|---|---|
| **Overpass / OpenStreetMap** | Tu posición | Límite de velocidad de la vía (se puede desactivar en Ajustes) |
| **Open-Meteo** | Tu posición redondeada a ~1 km | Tiempo actual |
| **Geocodificador del sistema** | Tu posición | Saber en qué provincia estás |
| **Ministerio (datos abiertos de carburantes)** | Solo la provincia | Precios. La gasolinera más cercana se calcula en el móvil |
| **Spotify** | Login y búsquedas | Biblioteca, búsqueda y reproducción |

## Ajuste restringido (Android 13+)

Si instalas el APK a mano (sin Play Store), Android bloquea el acceso a notificaciones y muestra *"Ajuste restringido"*. Para desbloquearlo: **Ajustes → Apps → CarDash → menú ⋮ → Permitir ajustes restringidos**, y vuelve a activar el interruptor. El onboarding tiene un botón que lleva directamente a *Info de la app*.
