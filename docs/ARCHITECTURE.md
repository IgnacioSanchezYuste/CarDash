# Arquitectura

Un solo módulo `:app`: MVVM con `StateFlow`, Hilt (KSP) y DataStore. Los ViewModels solo dependen de las interfaces de `domain/repository`, así que en los tests se sustituyen por fakes.

```
UI (Compose)  ──▶  ViewModel (StateFlow)  ──▶  Repository (interfaz de domain)
                                                    │
                     data/ (implementación) ◀───────┘
                     NotificationListener · MediaSession · App Remote · Bluetooth · Red · DataStore
```

## Paquetes

```
com.cardash
├── CarDashApp / MainActivity   # Hilt, edge-to-edge, ciclo de vida (Spotify, ubicación, llamadas, modo coche)
├── di/                         # bindings de Hilt y DataStore
├── domain/
│   ├── model/                  # MediaState, ParsedNavigation, CarSettings, BrowseItem…
│   └── repository/             # interfaces
├── data/
│   ├── notifications/          # NotificationListenerService y parser de Maps/Waze
│   ├── media/                  # MediaSessionManager + MediaController (cualquier reproductor)
│   ├── spotify/                # App Remote (explorar, reproducir, cola), login y Web API (búsqueda)
│   ├── messages/               # parser de MessagingStyle, respuesta con RemoteInput, lectura por voz y respuesta automática
│   ├── calls/                  # estado de llamada (TelephonyCallback) y contestar/colgar (TelecomManager)
│   ├── driving/                # límite de velocidad (Overpass), tiempo (Open-Meteo), gasolineras (Ministerio), calendario
│   ├── obd/                    # ELM327 por RFCOMM y parser de PIDs y averías
│   ├── trips/                  # diario de viajes en DataStore
│   └── settings/               # CarSettings en JSON dentro de DataStore
├── core/
│   ├── car/                    # CarModeManager, receptor Bluetooth, asociación CompanionDeviceManager
│   ├── location/               # LocationManager solo con la app visible
│   ├── time/                   # orto y ocaso (algoritmo NOAA, local)
│   ├── net/                    # HttpURLConnection con timeouts
│   ├── voice/                  # TextToSpeech con audio de navegación
│   ├── system/                 # reloj, batería, lanzador de apps externas
│   └── permissions/            # estado de cada permiso por función
└── ui/
    ├── shell/                  # barra lateral, pestañas, avisos de pantalla dividida y overlays
    ├── home/ driving/          # Inicio: próximo giro, velocímetro, tarjetas de conducción
    ├── media/ library/         # reproductor y biblioteca de Spotify
    ├── messages/ phone/        # aviso de mensajes, llamada entrante y favoritos
    ├── car/ settings/          # pestaña Coche (estado, mantenimiento, viajes, gasolina, ajustes)
    ├── navigation/ header/     # tarjeta de navegación, compartir llegada, hora y batería
    ├── onboarding/             # explicación del acceso a notificaciones
    └── theme/ components/      # paletas de día y de noche, botones grandes
```

## Flujos clave

**Modo coche.** El receptor `ACL_CONNECTED` solo actúa si el dispositivo es el coche elegido. `CarModeManager` abre `MainActivity` con `EXTRA_FROM_CAR`, que pone Maps al lado en `onResume`. La asociación con `CompanionDeviceManager` es la que permite a Android abrir la app desde segundo plano. Si aun así lo bloquea, se muestra una notificación. Al desconectar se guarda el aparcamiento, se cierra el viaje y se emite `closeRequests`.

**Notificaciones.** Un único `CarDashNotificationListener` las reparte según el tipo:
- `CATEGORY_CALL`: llamadas.
- Maps y Waze: navegación.
- El resto: mensajes.

La primera sincronización marca como vistas las notificaciones antiguas para que no se anuncien.

**Spotify.** El login se lanza desde CarDash (en Android 15+ el sistema bloquea la pantalla de Spotify si se abre desde segundo plano). El token sirve para la búsqueda de la Web API. La reproducción y la cola van por App Remote.

**Modo noche.** `CarColors` lee una paleta guardada en un `mutableStateOf`, así que al cambiarla se recompone toda la UI sin recrear la actividad.

## Tests

`./gradlew testDebugUnitTest` ejecuta 79 tests en la JVM (sin emulador):

| Test | Cubre |
|---|---|
| `MapsNotificationParserTest` | Formatos ES/EN, Waze, unidades, maniobras, notificaciones que no son navegación, entradas corruptas |
| `NotificationNavigationRepositoryTest` | Alta y baja de la notificación, fallo del icono |
| `MediaViewModelTest` | Posición extrapolada con tiempo virtual, pausa y comandos |
| `ShellViewModelTest` | Onboarding y máquina de estados de la pantalla dividida |
| `LibraryViewModelTest` | Navegación, reproducción, cola, paginación, reintentos y estados de conexión |
| `MessageNotificationParserTest` | Chats individuales y de grupo, mensajes propios y ya vistos, resúmenes |
| `ObdParserTest` | PIDs con y sin espacios, consumo, tensión, averías clásicas y CAN |
| `DrivingDataTest` | Límites de OSM, tiempo, gasolineras, provincias, orto y ocaso |
| `PersistenceTest` | Ajustes y viajes (ida y vuelta, datos corruptos), mantenimiento y búsqueda de Spotify |
| `HeaderViewModelTest`, `NavigationViewModelTest` | Hora, batería y tarjeta de navegación |
