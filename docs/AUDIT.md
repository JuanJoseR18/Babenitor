# Auditoría de la app Babenitor

**Fecha:** 08/12/2026 · **Rama:** `esp32-integration` (commit `940bef2`)
**Referencia:** `Babenitor-Doc/Docs/12. Plan_App_Movil.md` (en adelante, "la spec"). Se consultaron `3. Elicitación_Requisitos.md` (criterios completos de HU-07 y HU-10 a HU-15) y `2. Acta_Constitución.md` (RF, RNF y alcance).
**Alcance:** todo `app/src/main` y `app/src/test`, el manifiesto, `res/xml/*`, los archivos Gradle y `docs/AUDIO_BOARD_API.md`. Fase 1: solo lectura; no se cambió código.

Las rutas de código son relativas a `app/src/main/java/com/uvitos/babenitor/`, salvo que digan otra cosa.

---

## 1. Resumen

**Build y pruebas (resultado real):**

- *(Cerrado en el paso 1.)* `./gradlew testDebugUnitTest assembleDebug` → **falla antes de empezar**: `./gradlew: Permiso denegado` (código 126). `gradlew` está en git sin permiso de ejecución (modo `100644`). Ver A-01.
- `bash ./gradlew testDebugUnitTest assembleDebug` → **BUILD SUCCESSFUL**. 16 pruebas, 0 fallos: `AlertEngineTest` 10, `Esp32JsonTest` 5, `ExampleUnitTest` 1 (de plantilla). El APK debug se genera.

**Hallazgos (82 filas, con A-02 y A-03 ya cerrados por P1, A-01 por el paso 1 y A-85 y A-105 por el paso 2, A-136 y A-137 por el paso 4, A-138 por el paso 5, A-05 a A-07 por el paso 22, A-80 a A-83 y A-86 por el paso 17, A-84 por el paso 18, A-40 y A-41 por el paso 10, A-24 y A-25 por el paso 6, A-11, A-14 y A-15 por el paso 7, A-20 y A-22 por el paso 8, A-30 y A-35 por el paso 9, A-53 por el paso 11, A-61 por el paso 12, A-04 por el paso 13, A-70 y A-74 por el paso 14, A-71 por el paso 15, A-72 por el paso 16, A-91 por el paso 20; A-133 sigue abierto porque el usuario descartó el paso 3):**

| Estado | Cantidad |
| ------ | -------: |
| Cumple | 68 |
| Parcial | 6 |
| Falta | 2 |
| Incorrecto | 3 |
| Sobra | 3 |

| Severidad (sin contar las filas que Cumplen) | Cantidad |
| -------------------------------------------- | -------: |
| Bloqueante | 0 |
| Alta | 1 |
| Media | 1 |
| Baja | 12 |

**Las 3 cosas más graves:**

1. *(Corregido en el paso 2.)* **La pausa silencia la desconexión y notifica eventos viejos** (A-85, A-105): si un dispositivo se cae durante la pausa, el aviso se retiene hasta reanudar, y al reanudar llegan alertas de eventos que ya terminaron, con la hora de la reanudación.
2. *(Corregido en los pasos 12 a 16.)* **Faltan 3 alertas Must y una cuarta está a medias** (A-61, A-70, A-71, A-72): no hay alerta de temperatura, caída ni movimiento anormal. "Posición anormal" solo existe como "Bebé boca abajo".
3. *(Corregido en el paso 10.)* **Con dos o más zonas seguras la alarma de zona es falsa todo el tiempo** (A-41): el motor alerta "salió" por cada zona segura en la que el bebé no está, aunque esté dentro de otra. Además, los textos de zona no son los obligatorios.

**Pistas iniciales:**

| Pista | Resultado |
| ----- | --------- |
| Temperatura sin alerta ni rango | **Confirmada** (A-61) |
| Sin caída ni movimiento tipo convulsión; postura solo "Boca abajo" | **Confirmada** (A-70 a A-72) |
| "Escuchar" es un stub | **Confirmada** (A-110). Además, el botón está oculto, no deshabilitado |
| Pausa: la cola no se limpia al terminar el evento | **Confirmada** (A-105), y es peor de lo descrito: también retiene la desconexión (A-85) |
| `lateinit bridge` leído antes de `init` | **Descartada como fallo actual.** `telemetry` es un getter y los dos puntos de entrada llaman a `init` antes (A-140). Queda como riesgo latente |
| Tráfico sin cifrar hacia cualquier dominio | **Confirmada** (A-136) |
| `allowBackup="true"` sin exclusiones | **Confirmada** (A-133) |
| IP manual sin validar, imágenes sin límite | **Confirmada** (A-137, A-138). El límite falta también en `/status` |
| Errores tragados | **Confirmada en parte** (A-139). En `AlertNotifier` el `catch` es razonable; en el puente, `runCatching` también atrapa la cancelación |
| Inicio refresca la cámara cada 600 ms | **Confirmada** (A-05). Zonas hace lo mismo (A-06) |
| Divergencia de hardware | **Confirmada** respecto a la spec. P1 la resolvió: el código coincide con el hardware real y la spec es la que se corrige (A-02) |
| "Buenas noches" fijo | **Confirmada** (A-15) |
| Faltan "No hay zonas configuradas…" y "Sin conexión con Babenitor" | **Descartada.** Las dos existen (`HomeScreen.kt:182`, `ZonesScreen.kt:150`, `HomeScreen.kt:424`, `Components.kt:190`). Lo que falla es *cuándo* aparece "Sin conexión con Babenitor" (A-84) |

---

## 2. Tabla de hallazgos

Estados: **Cumple**, **Parcial**, **Falta**, **Incorrecto**, **Sobra**. Severidad: **Bloqueante** (rompe lo que funciona o puede ocultar un evento real), **Alta**, **Media**, **Baja**. Las filas que Cumplen no llevan severidad.

### 2.1 Build y contrato con los dispositivos

| ID | Ref. | Estado | Severidad | Evidencia | Qué hay que cambiar |
| -- | ---- | ------ | --------- | --------- | ------------------- |
| A-01 | Build | Cumple (paso 1) | Media | `git ls-files -s gradlew` → `100644`; `./gradlew` → "Permiso denegado" (126) | `git update-index --chmod=+x gradlew` y commit |
| A-02 | Spec §2, Acta RF-04 y RF-07 | Cumple | — | `esp32/Esp32Integration.kt:15-18`: placa "Cámara" + placa "Sonido y temperatura", lo que coincide con el hardware real (P1). Pendiente: la spec §2 (en `Babenitor-Doc`) y la descripción de `temperature_c` en `docs/AUDIO_BOARD_API.md` (paso 12) | — |
| A-03 | Spec §2 `/info` | Cumple | — | `esp32/Esp32Integration.kt:17` `type=audio` corresponde a la placa de sonido y temperatura (P1) | — |
| A-04 | Spec §2 eventos de movimiento | Cumple (paso 13) | Alta | `esp32/Esp32Json.kt:11-22` solo lee `face_down` y `posture`; la spec no nombra los campos de caída ni de movimiento anormal | Acordar los nombres de los campos (P2), luego el parser y sus pruebas |
| A-05 | Spec §2 (`/capture` solo en Zonas), §8 (video fuera de alcance) | Cumple (paso 22) | Alta | `ui/screens/HomeScreen.kt:429` pide `/debug.jpg` cada 600 ms (`ui/components/CameraImage.kt:21,40-52`), con la etiqueta "EN VIVO" (`HomeScreen.kt:440`) | Quitar la imagen de Inicio y dejar el estado en texto (P3). Además baja la carga del ESP32-CAM, que es el riesgo técnico principal |
| A-06 | HU-01, Spec §2 | Cumple (paso 22) | Media | `ui/screens/ZonesScreen.kt:90` refresca `/capture` cada 600 ms mientras Zonas está abierta | Pedir una sola foto al abrir, con un botón "Actualizar foto" |
| A-07 | Spec §2 | Cumple (paso 22) | Baja | `ui/components/CameraImage.kt:24` usa `/debug.jpg`, que no está en el contrato | Se va con A-05 |

### 2.2 HU-08 Estado reciente (Must)

| ID | Ref. | Estado | Severidad | Evidencia | Qué hay que cambiar |
| -- | ---- | ------ | --------- | --------- | ------------------- |
| A-10 | HU-08 CA-1 zona, temperatura, sonido | Cumple | — | `ui/screens/HomeScreen.kt:98-117`: "Tranquilo", "Llanto", "Sonido fuerte"; zona por nombre | — |
| A-11 | HU-08 CA-1 hora de la última actualización | Cumple (paso 7) | Baja | `HomeScreen.kt:323-327` muestra "Actualizado hace X s", no la hora | Mostrar la hora (`formatClockTime`) |
| A-12 | HU-08 CA-2 actualización continua | Cumple | — | `ui/BabenitorApp.kt:61` observa la telemetría; `service/MonitorService.kt` mantiene la consulta. Falta la prueba manual de 30 min | — |
| A-13 | HU-08 CA-3 "No detectado" | Cumple | — | `HomeScreen.kt:100` | — |
| A-14 | HU-08 CA-4 "Sin datos recientes" + hora del último dato | Cumple (paso 7) | Media | `HomeScreen.kt:99` dice "Sin datos recientes" sin hora; `:325` dice "hace más de 30 s"; con el sensor desconectado, `:109-111` dice "Temperatura no disponible" en vez de "Sin datos recientes". La lógica vive en el Composable y no tiene pruebas (la matriz §10 pide pruebas de "datos viejos" y "No detectado") | Sacar el texto de estado a una función pura y probarla; mostrar "Sin datos recientes" + hora por dispositivo |
| A-15 | RNF-06, textos | Cumple (paso 7) | Baja | `HomeScreen.kt:128` "Buenas noches" a cualquier hora; `:222` "Cuna · Habitación" fijo | Saludo según la hora, o quitarlo; quitar la etiqueta fija |

### 2.3 HU-07 Notificaciones (Must)

| ID | Ref. | Estado | Severidad | Evidencia | Qué hay que cambiar |
| -- | ---- | ------ | --------- | --------- | ------------------- |
| A-20 | HU-07 CA-1 tipo y hora | Cumple (paso 8) | Baja | `alerts/AlertNotifier.kt:205-212`: la hora sí aparece (`setWhen`), pero el tipo (Zona, Llanto…) no se muestra; solo el título | Agregar `setSubText(category.label)` |
| A-21 | HU-07 CA-2 bloqueado o app cerrada | Cumple | — | Servicio en primer plano (`service/MonitorService.kt:37-68`), canales `IMPORTANCE_HIGH` (`AlertNotifier.kt:163-183`). Falta probarlo en el teléfono | — |
| A-22 | HU-07 CA-3 abrir el detalle | Cumple (paso 8) | Media | `AlertNotifier.kt:244-248` abre `MainActivity` sin el id de la alerta y con el mismo `requestCode` (0) para todas; la app abre en Inicio (`ui/BabenitorApp.kt:58`) | Pasar el id en el intent, usar un `requestCode` por alerta y abrir Alertas con el detalle |
| A-23 | HU-07 CA-4 notificaciones desactivadas | Cumple | — | `HomeScreen.kt:194-203` (texto exacto + "Activar"), `ui/screens/SettingsScreen.kt:104-126` ("Permitir"), permiso pedido en `MainActivity.kt:237-239` | — |
| A-24 | HU-07, HU-10, HU-12 (no hay pausa indefinida) | Cumple (paso 6) | Alta | `data/MonitorRepository.kt:176` y `SettingsScreen.kt:97-103`: el interruptor "Notificar alertas" apaga sin límite de tiempo todas las notificaciones salvo boca abajo, incluida la desconexión | Pregunta P4. Recomendación: quitar el interruptor; el permiso de Android ya cubre el caso |
| A-25 | HU-10, HU-12 | Cumple (paso 6) | Alta | `AlertNotifier.kt:233` acción "Detener" → `MonitorService.kt:38-43` apaga toda la vigilancia hasta que se vuelva a abrir la app, sin aviso | Pregunta P4 |
| A-26 | HU-07 | Parcial | Baja | `AlertNotifier.kt:176` `setBypassDnd(true)` no tiene efecto sin el acceso a "No molestar" | No contar con eso; documentarlo en la prueba manual |

### 2.4 HU-01 Configurar zonas (Must)

| ID | Ref. | Estado | Severidad | Evidencia | Qué hay que cambiar |
| -- | ---- | ------ | --------- | --------- | ------------------- |
| A-30 | HU-01 CA-1 guardar | Cumple (paso 9) | Media | El "Guardar" del diálogo (`ZonesScreen.kt:306-335`) solo cambia el borrador; se persiste con "Guardar cambios" (`:236-246`). Si el cuidador cambia de pestaña, la zona se pierde sin aviso | Persistir al tocar "Guardar" (o avisar que hay cambios sin guardar) |
| A-31 | HU-01 CA-2 editar, eliminar, aplica de inmediato | Cumple | — | `ZonesScreen.kt:102-109, 215-220`; `MonitorRepository.kt:216-220`; el motor lee las zonas en cada evaluación (`:116`) | — |
| A-32 | HU-01 CA-3 zona incompleta | Cumple | — | `ZonesScreen.kt:311`, texto exacto | — |
| A-33 | HU-01 CA-4 cámara desconectada | Cumple | — | `ZonesScreen.kt:139-146` (texto exacto) y `:89` (no deja crear) | — |
| A-34 | HU-01 persistencia (matriz §10) | Cumple | — | `data/AppPreferences.kt:143-173`; se cargan al iniciar (`MonitorRepository.kt:77`) | — |
| A-35 | Matriz §10 HU-01 | Cumple (paso 9) | Media | No hay pruebas de `ZoneRect.contains` (bordes) ni de la ida y vuelta del JSON de zonas | Sacar el codec JSON a funciones puras y probarlo |

### 2.5 HU-02 Alerta de zona (Must)

| ID | Ref. | Estado | Severidad | Evidencia | Qué hay que cambiar |
| -- | ---- | ------ | --------- | --------- | ------------------- |
| A-40 | HU-02 CA-1 texto | Cumple (paso 10) | Media | `alerts/AlertEngine.kt:92-96`: título "Zona de riesgo" + "El bebé entró en «X»" | Título literal "Zona de riesgo: [nombre]" |
| A-41 | HU-02 CA-2, Spec §5 | Cumple (paso 10) | Alta | `AlertEngine.kt:87-91` crea una alerta por **cada** zona segura en la que el bebé no está: con dos zonas seguras, estar en una dispara "salió" de la otra. No revisa que "estaba dentro". Texto "Fuera de zona segura" / "El bebé salió de «X»" | Regla: el bebé estaba en alguna zona segura y ya no está en ninguna → una sola alerta "El bebé salió de la zona segura". Pruebas con 2 zonas seguras |
| A-42 | HU-02 CA-3 sin falsa alarma dentro de la segura | Cumple | — | Con una zona segura: `AlertEngineTest` `briefExitResetsDwellTimer`. Con varias (paso 10): `babyInOneOfTwoSafeZonesGivesNoAlert`, `movingBetweenSafeZonesIsNotLeaving` | — |
| A-43 | HU-02 CA-4 sin zonas | Cumple | — | `HomeScreen.kt:180-189`, `ZonesScreen.kt:148-155`, texto exacto | — |
| A-44 | Spec §5 "No detectado" no es salida | Cumple | — | `AlertEngine.kt:83`; prueba `AlertEngineTest.kt:78-82` | — |
| A-45 | Spec §5 permanencia mínima, una alerta por zona | Cumple | — | `AlertEngine.kt:62` (3 s, dentro de los 10 s); desde el paso 10, una clave para "fuera de las zonas seguras" y una por zona de riesgo (`zoneConditions` en `AlertEngine.kt`); pruebas `leavingSafeZoneNeedsDwellTime`, `briefExitResetsDwellTimer` | — |

### 2.6 HU-03 Llanto y HU-04 Sonido fuerte (Must)

| ID | Ref. | Estado | Severidad | Evidencia | Qué hay que cambiar |
| -- | ---- | ------ | --------- | --------- | ------------------- |
| A-50 | HU-03 CA-1 | Cumple | — | `AlertEngine.kt:108-112` "El bebé está llorando"; prueba `AlertEngineTest.kt:84-92` | — |
| A-51 | HU-03 CA-4 "Audio no disponible" | Cumple | — | `HomeScreen.kt:113`; un estado desconocido → `NoDisponible` (`esp32/Esp32Json.kt:31`) | — |
| A-52 | HU-04 CA-1 | Cumple | — | `AlertEngine.kt:113-117` "Sonido fuerte en la habitación"; la app no aplica umbral | — |
| A-53 | Matriz §10 HU-03/04 | Cumple (paso 11) | Baja | No hay prueba del motor para `loud`, para `quiet` (sin falsa alarma) ni para datos de audio viejos | Agregar las pruebas |
| A-54 | Spec §2 | Sobra | Baja | `Esp32Json.kt:28-41` lee `crying`, `humidity` y `sound_db`, que no están en el contrato de la spec; `humidity` y `sound_db` no se usan | Se decide con P1 |

### 2.7 HU-06 Temperatura (Must)

| ID | Ref. | Estado | Severidad | Evidencia | Qué hay que cambiar |
| -- | ---- | ------ | --------- | --------- | ------------------- |
| A-60 | HU-06 mostrar el valor | Cumple | — | `HomeScreen.kt:109-111` | — |
| A-61 | HU-06 CA-1, CA-2, Spec §5, §7 | Cumple (paso 12) | Alta | `model/Models.kt:65` `AlertCategory.Temperatura` solo se usa para un ícono (`ui/components/Components.kt:176`); el motor no tiene regla ni rango | Constante de rango con valor provisional (P5), regla del motor, texto "Temperatura fuera de rango: [valor] °C" y pruebas (fuera, dentro, `null`) |
| A-62 | HU-06 CA-4 lectura no válida | Cumple | — | `HomeScreen.kt:111`; `null` y NaN → `null` (`Esp32Json.kt:26-27`); prueba `Esp32JsonTest.kt:163-168` | — |

### 2.8 HU-13, HU-14, HU-15 Movimiento (Must)

| ID | Ref. | Estado | Severidad | Evidencia | Qué hay que cambiar |
| -- | ---- | ------ | --------- | --------- | ------------------- |
| A-70 | HU-13 CA-1 | Cumple (paso 14) | Alta | `AlertEngine.kt:74-81` alerta solo con `face_down`, con el título "Bebé boca abajo"; categoría `BocaAbajo` (`Models.kt:60`), canal y banner "Bebé boca abajo" (`AlertNotifier.kt:163`, `HomeScreen.kt:403`) | Evento de postura anormal (P2) → "Posición anormal del bebé". La categoría y el canal pasan a ser de seguridad |
| A-71 | HU-14 CA-1 | Cumple (paso 15) | Alta | No hay campo, regla ni texto | Regla + "Posible caída del bebé" + pruebas. Pendiente de probar con el dispositivo |
| A-72 | HU-15 CA-1 | Cumple (paso 16) | Alta | No hay campo, regla ni texto | Regla + "Movimiento anormal del bebé: revísalo" (sin "convulsión") + pruebas. Pendiente de probar con el dispositivo |
| A-73 | HU-13 CA-3 sin datos de cámara | Cumple | — | `freshCameraStatus` (`AlertEngine.kt:43-46`); prueba `AlertEngineTest.kt:45-50` | — |
| A-74 | Spec §4 (alertas de seguridad durante la pausa) | Cumple (paso 14) | — | Boca abajo salta la pausa (`AlertEngine.kt:79`, `MonitorRepository.kt:149`). Falta extenderlo a caída y movimiento y que el PO lo confirme (P6) | — |

### 2.9 HU-10 Desconexión (Must)

| ID | Ref. | Estado | Severidad | Evidencia | Qué hay que cambiar |
| -- | ---- | ------ | --------- | --------- | ------------------- |
| A-80 | HU-10 CA-1 texto | Cumple (paso 17) | Media | `MonitorRepository.kt:124-132`: "Desconexión" / "Cámara desconectada: la vigilancia de posición, zonas y boca abajo no está activa." | Texto literal "Dispositivo de [cámara / temperatura] desconectado: el monitoreo de [ubicación y sonido / temperatura] no está activo." (depende de P1) |
| A-81 | HU-10 CA-1 umbral de tiempo, Spec §7 | Cumple (paso 17) | Media | `esp32/HttpEsp32Bridge.kt:252-254`: 3 consultas fallidas seguidas, no un tiempo. Con 2 s de conexión + 3 s de lectura, el aviso tarda de 3 a ~18 s | Constante de tiempo con nombre, con valor provisional (P8) |
| A-82 | HU-10 | Cumple (paso 17) | Media | `MonitorRepository.kt:124` exige que el dispositivo haya estado conectado. Si la app arranca (o Android reinicia el servicio) con una placa apagada, no hay alerta, solo el estado "1 dispositivo conectado" | Alertar también cuando una placa no responde tras el tiempo de gracia de búsqueda |
| A-83 | HU-10 CA-2 texto | Cumple (paso 17) | Baja | `MonitorRepository.kt:133-136`: "Conexión recuperada" / "Cámara conectada de nuevo." | "Dispositivo de [cámara / temperatura] conectado de nuevo" |
| A-84 | HU-10 CA-3 el celular pierde la red | Cumple (paso 18) | Media | No hay verificación de la red del celular. "Sin conexión con Babenitor" aparece solo si fallan las dos placas (`Components.kt:190`, `HomeScreen.kt:424`) y además salen dos alertas que culpan a los dispositivos | Detectar que el celular no está en Wi-Fi o que ninguna placa responde; mostrar el texto y no culpar a las placas (P9) |
| A-85 | Spec §4 (la desconexión no se silencia) | Cumple (paso 2) | **Bloqueante** | `MonitorRepository.kt:129-131` → `raiseAlertOnce` (`:149-151`): la desconexión tiene `bypassPause = false` y queda retenida durante la pausa | La desconexión no se retiene durante la pausa |
| A-86 | Matriz §10 HU-10, HU-11, HU-12 | Cumple (paso 2: deduplicación y pausa en `alerts/AlertTracker.kt`; paso 17: desconexión en `alerts/DeviceAlerts.kt`, las dos con pruebas) | Media | La desconexión, la deduplicación y la pausa viven en `MonitorRepository` (objeto Android) sin pruebas | Sacar esa lógica a una clase pura y probarla |

### 2.10 HU-11 Una alerta por evento (Should)

| ID | Ref. | Estado | Severidad | Evidencia | Qué hay que cambiar |
| -- | ---- | ------ | --------- | --------- | ------------------- |
| A-90 | HU-11 CA-1 evento continuo | Cumple | — | `MonitorRepository.kt:146-148, 117` | — |
| A-91 | HU-11 CA-2 intervalo para volver a alertar | Cumple (paso 20) | Media | No hay intervalo: si el estado alterna (llanto, tranquilo, llanto), cada cambio notifica | Constante `REALERT_AFTER_MS` provisional (P8) + pruebas |
| A-92 | HU-11 CA-3 tipos distintos | Cumple | — | Claves distintas por tipo (`AlertEngine.kt:123-127`) | — |
| A-93 | HU-11 CA-4 alerta no entregada | Cumple | — | Sin datos frescos se cierran los eventos (`AlertEngine.kt:43-51`) y al volver se levantan de nuevo | — |

### 2.11 HU-12 Pausar alertas (Could)

| ID | Ref. | Estado | Severidad | Evidencia | Qué hay que cambiar |
| -- | ---- | ------ | --------- | --------- | ------------------- |
| A-100 | HU-12 CA-1 | Cumple | — | `ui/screens/AlertsScreen.kt:95-105`; "Alertas en pausa hasta [hora]" (`Components.kt:197-198`) | — |
| A-101 | Spec §7 duraciones | Parcial | Baja | `AlertsScreen.kt:102-104`: 15, 30 y 60 escritos a mano | Constante con nombre, valor provisional |
| A-102 | HU-12 CA-2 | Cumple | — | `MonitorRepository.kt:188-193` + "Las alertas se reanudaron." | — |
| A-103 | HU-12 CA-3 | Cumple | — | `AlertsScreen.kt:91-92`, `MonitorRepository.kt:197-202` | — |
| A-104 | HU-12 CA-4 sin duración | Cumple | — | Cada botón ya es una duración: no se puede pausar sin elegir una | — |
| A-105 | Spec §5 (lo que termina en la pausa no se notifica) | Cumple (paso 2) | Alta | `MonitorRepository.kt:149-151` encola; `clearEvent` (`:156-158`) no saca de la cola; `flushPendingAlerts` (`:179-182`) notifica todo con la hora de reanudar (`:161`) | Al terminar el evento, sacarlo de la cola; al reanudar, notificar solo lo activo, con la hora del evento + pruebas |
| A-106 | HU-12 | Parcial | Baja | Inicio muestra la pausa (`HomeScreen.kt:190-193`) pero sin "Reanudar" | Agregar la acción "Reanudar" al banner de Inicio |

### 2.12 HU-05 Escuchar (Should) y HU-09 Historial (opcional)

| ID | Ref. | Estado | Severidad | Evidencia | Qué hay que cambiar |
| -- | ---- | ------ | --------- | --------- | ------------------- |
| A-110 | HU-05 CA-1 a CA-4 | Falta | Media | `Models.kt:200` `LIVE_AUDIO_SUPPORTED = false`; `Esp32Integration.kt:114` no hace nada; el botón está oculto (`HomeScreen.kt:296`); `liveAudioAvailable` depende de la placa de temperatura (`Models.kt:202-203`), pero la spec pone `/audio` en el ESP32 #1 | Reproducir el stream `/audio` sin guardarlo. Depende del firmware y de P1 |
| A-111 | HU-05 CA-3 texto | Falta | Baja | `BabenitorApp.kt:95` usa "El audio en vivo aún no está disponible." | "El audio en vivo solo está disponible conectado al Wi-Fi de la casa." |
| A-120 | HU-09 CA-1 a CA-3 | Cumple | — | Filtro de 24 h (`BabenitorApp.kt:110-111`), la más reciente primero (`MonitorRepository.kt:173`), texto vacío exacto (`AlertsScreen.kt:289`). Ojo: el acta dice que la app no guarda la lista (P7) | — |
| A-121 | HU-09 | Parcial | Baja | El historial en memoria crece sin límite (solo se recorta a 300 al guardar, `AppPreferences.kt:197`); se guardan alertas de más de 24 h; `isToday` se calcula al cargar y no cambia a medianoche (`AppPreferences.kt:190`) | Podar las de más de 24 h al guardar y al cargar; prueba del filtro |

### 2.13 RNF y seguridad mínima

| ID | Ref. | Estado | Severidad | Evidencia | Qué hay que cambiar |
| -- | ---- | ------ | --------- | --------- | ------------------- |
| A-130 | RNF-01 < 10 s | Cumple | — | Consulta cada 1 s + permanencia de 3 s. Excepción: desconexión (A-81). Falta medirlo en el teléfono | — |
| A-131 | RNF-04 30 min | Cumple | — | Wake lock y Wi-Fi lock (`service/MonitorService.kt:76-88`). Falta la prueba de 30 min. `WIFI_MODE_FULL_HIGH_PERF` está obsoleto desde Android 14: comprobar en el teléfono que el Wi-Fi no se duerme | — |
| A-132 | RNF-06 sin términos técnicos | Parcial | Baja | Ajustes, en la sección principal: "dirección IP… monitor serie" (`SettingsScreen.kt:70-71`), «babe-cam» (`:216`), "IP manual" (`:232`), "firmware" (`:250`), "tipo «…»" (`:252`) | Mover "Dispositivos" a "Ajustes avanzados" |
| A-133 | RNF-07 sin copias en la nube | Incorrecto | Alta | `AndroidManifest.xml:20-22` `allowBackup="true"`; `res/xml/data_extraction_rules.xml` y `backup_rules.xml` sin exclusiones → las SharedPreferences `babenitor` (zonas, historial, IPs: `AppPreferences.kt:11`) viajan a la copia de Google | **Riesgo aceptado por el usuario:** la copia se mantiene (paso 3 descartado). Hay que actualizar RNF-07 en la spec y el acta |
| A-134 | RNF-07 no se guardan imágenes ni audio | Cumple | — | Las imágenes solo viven en memoria (`CameraImage.kt`); no se escribe ningún archivo | — |
| A-135 | RNF-09 permisos de Android 13+ y 14+ | Cumple | — | `POST_NOTIFICATIONS` (`AndroidManifest.xml:12`, se pide en `MainActivity.kt:237`); tipo `connectedDevice` (`:14,45`; `MonitorService.kt:47-55`) con el requisito previo `CHANGE_NETWORK_STATE` (`:10`). Pendiente en el teléfono: que el reinicio `START_STICKY` no choque con la restricción de Android 12+ para iniciar servicios en primer plano desde segundo plano | — |
| A-136 | Spec §6 seguridad mínima: sin cifrar solo en la red local | Cumple (paso 4) | Media | `res/xml/network_security_config.xml:7` permite tráfico sin cifrar a cualquier destino. La configuración no acepta rangos de IP | Validar en el puente que el host sea IPv4 privada, de enlace local o `.local` antes de cada petición (junto con A-137) |
| A-137 | Spec §6 la IP manual se valida | Cumple (paso 4) | Media | `HttpEsp32Bridge.kt:67-70, 72-73, 158`, `AppPreferences.kt:136-141`: cualquier texto (un dominio de Internet, `a/b?c`) termina en la URL | Validar (IPv4 privada o `.local`, puerto opcional) y mostrar un error claro en Ajustes |
| A-138 | Spec §6 tamaño máximo de respuesta | Cumple (paso 5) | Media | `HttpEsp32Bridge.kt:166` `readBytes()` sin límite para `/status`, `/info` e imágenes | Leer con un tope (por ejemplo, 16 KiB para JSON y 512 KiB para JPEG) y fallar si se pasa |
| A-139 | Errores tragados | Parcial (paso 5: el puente ya no traga la cancelación y registra las fallas de imagen; falta el notificador, paso 24) | Baja | `HttpEsp32Bridge.kt:79` (falla de imagen sin registro); `:72, 100` `runCatching` atrapa también `CancellationException` (al detener se cuenta un fallo falso); `:192-193, 199`; `AlertNotifier.kt:199, 218-220, 240-241` descarta la notificación en silencio | Registrar el error y dejar pasar la cancelación. En el notificador, registrar el motivo |

### 2.14 Arquitectura, concurrencia, código muerto y pruebas

| ID | Ref. | Estado | Severidad | Evidencia | Qué hay que cambiar |
| -- | ---- | ------ | --------- | --------- | ------------------- |
| A-140 | Pista `lateinit` | Cumple | — | `MonitorRepository.kt:29, 66`: `telemetry` es un getter, y `MainActivity.kt:236` y `MonitorService.kt:34` llaman a `init` antes de cualquier acceso. Riesgo solo si aparece otro punto de entrada | — |
| A-141 | Spec §1 flujo puente → repositorio → pantallas | Incorrecto | Baja | La UI llama al puente directo: `CameraImage.kt:42`, `BabenitorApp.kt:99, 196` | Exponer esas operaciones en el repositorio |
| A-142 | Concurrencia | Incorrecto | Baja | `HttpEsp32Bridge.kt:47` `discoveryListener` sin `@Volatile`: se escribe desde el hilo de NSD (`:185-188`) y se lee desde `Dispatchers.Default` (`:203-207`) | `@Volatile` o confinar el acceso a un solo hilo |
| A-143 | Código muerto | Sobra | Baja | `publishZones` (`Esp32Integration.kt:111`, `MonitorRepository.kt:219`), `outsideCrib` (`:58`), `postureConfidence`, `humidity` y `soundDb` (se leen y no se usan), `successIcon` (`Components.kt:201`), `Zone.rule` (se deduce del tipo) | Quitarlo en el paso de lo que Sobra |
| A-144 | Pruebas que no prueban nada | Sobra | Baja | `app/src/test/.../ExampleUnitTest.kt:15` (`2 + 2`), `app/src/androidTest/.../ExampleInstrumentedTest.kt` | Borrarlas |

---

## 3. Preguntas para el usuario

Divergencias que no me toca decidir. Cada una trae mi recomendación y los hallazgos y pasos que dependen de la respuesta.

**P1. Hardware: ¿dónde está el micrófono y qué temperatura se mide?**
La app y `AUDIO_BOARD_API.md` asumen una placa "Cámara" y otra "Sonido y temperatura" (temperatura **ambiente** + humedad). El acta y la spec dicen ESP32 #1 = cámara + micrófono y ESP32 #2 = temperatura **corporal** (MLX90614).
*Recomendación:* que el líder del firmware confirme cómo quedó el prototipo. Si el micrófono está en la segunda placa, se corrige la columna "Dispositivo" de la spec §2 (la spec misma lo permite) y la app se mantiene. En los dos casos, el campo `temperature_c` debe ser temperatura corporal.
*Depende:* A-02, A-03, A-54, A-80 (texto "ubicación y sonido / temperatura"), A-110 (de qué placa sale `/audio`), HU-06.

**P2. ¿Cómo se llaman los campos de los eventos de movimiento en `/status` de la cámara?**
La spec dice qué eventos existen, pero no sus nombres en el JSON. Hoy el firmware envía `face_down` y `posture`.
*Recomendación:* agregar tres booleanos: `abnormal_posture`, `fall` y `abnormal_motion`. La app acepta `face_down` como `abnormal_posture` mientras el firmware se actualiza. Con tu visto bueno actualizo `docs/AUDIO_BOARD_API.md` (o un documento equivalente para la cámara).
*Depende:* A-04, A-70, A-71, A-72 (HU-13 a HU-15).

**P3. ¿Se quita la imagen de la cámara de Inicio?**
Hoy Inicio descarga `/debug.jpg` cada 600 ms con la etiqueta "EN VIVO". En la práctica es video en vivo, que está fuera de alcance, y carga al ESP32-CAM.
*Recomendación:* quitarla de Inicio y dejar el estado en texto. Zonas pide una sola foto al abrir, con un botón "Actualizar foto".
*Depende:* A-05, A-06, A-07 y el paso de lo que Sobra.

**P4. ¿El cuidador puede apagar las alertas sin límite de tiempo?**
Hay dos formas: el interruptor "Notificar alertas" de Ajustes y la acción "Detener" de la notificación permanente. Las dos dejan al bebé sin vigilancia sin límite de tiempo, y la spec dice que no existe pausa indefinida.
*Recomendación:* quitar el interruptor (el permiso de Android ya cubre el caso) y quitar "Detener" de la notificación (detener solo desde la app, con confirmación). Si se quiere conservar alguno, que muestre un aviso permanente en Inicio.
*Depende:* A-24, A-25.

**P5. Rango de temperatura: ¿solo una constante o también editable en Ajustes?**
La spec §7 pide una constante; la §3 ("Preferencias: … rango de temperatura") y la fila de HU-06 ("Ajustes") sugieren que se puede editar.
*Recomendación:* constante con nombre, con un valor provisional comentado como "por definir con el pediatra", y que Ajustes la muestre en modo lectura. Necesito que me digas qué valor provisional poner: no lo voy a inventar.
*Depende:* A-61 (HU-06).

**P6. Durante la pausa: ¿se silencian la desconexión y las alertas de seguridad?**
La spec dice que, mientras el PO no decida, la desconexión **no** se silencia, y recomienda no silenciar posición, caída y movimiento.
*Recomendación:* aplicar eso ya. Ni la desconexión ni las alertas de seguridad se retienen durante la pausa; solo zona, llanto, sonido y temperatura.
*Depende:* A-74, A-85, A-105.

**P7. Historial: la app guarda la lista, pero el acta dice que no.**
El acta pone RF-12 fuera de alcance ("la aplicación notifica cada alerta, pero no guarda la lista"). La spec lo deja como HU-09 opcional al final. Hoy la app guarda hasta 300 alertas y muestra las de 24 h.
*Recomendación:* conservarlo, pero podar las de más de 24 h (menos datos guardados, mejor para RNF-07). Hay que registrar en el acta que el historial vuelve como opcional.
*Depende:* A-120, A-121 (paso HU-09).

**P8. Valores provisionales para lo que está por definir.**
Propongo estos valores provisionales, cada uno en una constante comentada:

- Tiempo sin datos para considerar desconectado un dispositivo: 15 s.
- Intervalo para volver a alertar el mismo evento: 60 s.
- Duraciones de pausa: 15, 30 y 60 min (las de hoy).

*Depende:* A-81, A-91, A-101.

**P9. Celular fuera de la red de la casa.**
Hoy salen dos alertas de "desconexión" que culpan a las placas.
*Recomendación:* si el celular no está en Wi-Fi, o ninguna de las dos placas responde, mostrar "Sin conexión con Babenitor" y enviar **una** notificación con ese texto en vez de dos de dispositivo. Así el cuidador sigue sabiendo que no hay vigilancia.
*Depende:* A-84.

**Nota (no es de la app):** el RNF-07 del acta todavía habla de un "servidor intermediario en la nube". La spec §1 pide registrar el cambio a "solo red local" en la EDT y el acta. Queda pendiente en la documentación.

### Respuestas del usuario (08/12/2026)

| Pregunta | Decisión | Efecto |
| -------- | -------- | ------ |
| P1 | ESP32 #1 = cámara; ESP32 #2 = micrófono + temperatura | La división de placas de la app es correcta (A-02 y A-03 pasan a Cumple en el código). Pendiente en `Babenitor-Doc`: corregir la columna "Dispositivo" de la spec §2 (fuera de este repo). La temperatura se trata como **corporal**, según el acta (MLX90614). `/audio` sale del ESP32 #2. Los textos de HU-10 se adaptan a las placas reales (paso 17) |
| P2 | Aprobados `abnormal_posture`, `fall` y `abnormal_motion`; `face_down` se acepta mientras tanto | Pasos 13 a 16 |
| P3 | Lo decide Claude: se quita la imagen de Inicio; Zonas pide una foto al abrir, con "Actualizar foto" | Paso 22 |
| P4 | Se quitan el interruptor "Notificar alertas" y la acción "Detener" | Paso 6 |
| P5 | Rango fijo alrededor de la temperatura promedio de un bebé, en una constante | Provisional: **36,5 – 37,5 °C** (promedio ≈ 37 °C), comentado como "por confirmar con el pediatra". Ajustes lo muestra en modo lectura (paso 12) |
| P6 | Sí: ni la desconexión ni las alertas de seguridad se retienen durante la pausa | Pasos 2, 14 a 16 |
| P7 | Se conserva el historial y se borran las alertas de más de 24 h | Paso 25 |
| P8 | 15 s para desconexión, 60 s para volver a alertar, pausas de 15/30/60 min | Pasos 17, 20, 21 |
| P9 | Una sola alerta "Sin conexión con Babenitor" cuando el celular sale de la red | Paso 18 |
| Paso 10 (09/12/2026) | Si hay zonas seguras y el bebé no está en ninguna, se alerta aunque nunca haya estado dentro (opción B) | Más conservadora que la spec §5, que dice "estaba en una zona segura". Puede alertar al crear la primera zona o si la zona quedó mal dibujada. Pendiente en `Babenitor-Doc`: ajustar la spec §5 (fuera de este repo) |
| Forma de trabajo | Pasos pequeños; el usuario hace los commits y el push | Cada paso de la hoja de ruta es un commit |

---

## 4. Pendientes por definir (no inventados)

| Valor | Dónde vivirá | Estado |
| ----- | ------------ | ------ |
| Rango normal de temperatura corporal | Constante en el motor de alertas | Provisional 36,5 – 37,5 °C (P5); lo confirma el pediatra |
| Tiempo sin datos para considerar desconectado un dispositivo | Constante en el motor de alertas | Provisional 15 s (P8) |
| Intervalo para volver a alertar el mismo evento | Constante en el motor de alertas | Provisional 60 s (P8) |
| Duraciones de pausa | Constante en el modelo | Provisional 15, 30 y 60 min (P8) |
| Umbral de sonido fuerte, posturas anormales, altura de caída, duración del movimiento anormal | Firmware del ESP32 #1 | La app no los aplica (correcto) |

---

## 5. Hoja de ruta

Cada paso es un commit pequeño que hace el usuario. Al terminar un paso se marca `[x]` y se actualiza el estado de sus hallazgos en la sección 2. Todos los pasos se cierran con `./gradlew testDebugUnitTest assembleDebug`, y con `./gradlew lint` si tocan el manifiesto, recursos o permisos. Las rutas son relativas a `app/src/main/java/com/uvitos/babenitor/` salvo `AndroidManifest.xml`, `res/`, `docs/` y `app/src/test/`.

**Decisión transversal:** la lógica que hoy vive en `MonitorRepository` (deduplicación, pausa, desconexión) pasa a una clase pura `alerts/AlertTracker.kt`, para poder probarla sin Android. Se crea en el paso 2 y los pasos 17, 18 y 20 la extienden. No se agregan librerías.

### Bloque A — Compilar

- [x] **Paso 1. `gradlew` ejecutable** — hecho: `./gradlew testDebugUnitTest assembleDebug` → BUILD SUCCESSFUL, 16 pruebas, 0 fallos.
  - Objetivo: que `./gradlew` funcione sin anteponer `bash`.
  - Cierra: A-01.
  - Archivos: `gradlew` (solo el permiso: `chmod +x gradlew`; git lo ve como `mode change 100644 => 100755`).
  - Criterio: `./gradlew testDebugUnitTest assembleDebug` corre directamente.
  - Prueba: ese mismo comando.
  - Depende: nada.

### Bloque B — Bloqueantes, seguridad y privacidad sobre lo que ya funciona

- [x] **Paso 2. Pausa correcta** — hecho: `./gradlew testDebugUnitTest assembleDebug` → BUILD SUCCESSFUL, 24 pruebas, 0 fallos (`AlertTrackerTest` 8 nuevas). Cambio respecto al plan: `AlertEngine.kt` no se tocó; la hora del evento la guarda `AlertTracker` al ver la clave por primera vez. Pendiente de probar en el celular.
  - Objetivo: la pausa nunca retiene la desconexión ni las alertas de seguridad, y al reanudar solo notifica lo que sigue activo.
  - Cierra: A-85, A-105, A-86 (la parte de pausa y deduplicación).
  - Archivos: nuevo `alerts/AlertTracker.kt` (claves activas, cola de la pausa, decisión de notificar); `data/MonitorRepository.kt` lo usa; `alerts/AlertEngine.kt` (`AlertCondition` lleva la hora del evento); nuevo `app/src/test/.../alerts/AlertTrackerTest.kt`.
  - Criterio: spec §5: "lo que termina durante la pausa no se notifica al reanudar; lo que sigue activo al reanudar sí". Spec §4 + P6: la desconexión y las alertas de seguridad no se silencian.
  - Prueba unitaria: (a) un evento que empieza y termina en la pausa → no se notifica; (b) un evento activo al reanudar → se notifica con la hora del evento; (c) una desconexión durante la pausa → se notifica de inmediato; (d) boca abajo durante la pausa → de inmediato; (e) un evento continuo → una sola notificación.
  - Prueba manual: pausar 15 min, apagar una placa → llega la desconexión.
  - Depende: nada.

- [ ] ~~**Paso 3. Sin copias de seguridad en la nube**~~ — **descartado por el usuario (08/12/2026): la copia de seguridad se mantiene.** A-133 queda abierto como riesgo aceptado: zonas, historial y direcciones siguen viajando a la copia de Google. Para que el código y la documentación coincidan, hay que cambiar RNF-07 en la spec §8 y en el acta (ver "Pendiente fuera de este repo").
  - Objetivo: que zonas, historial y direcciones no viajen a la copia de seguridad de Google.
  - Cierra: A-133.
  - Archivos: `AndroidManifest.xml` (`allowBackup="false"`), `res/xml/data_extraction_rules.xml` y `res/xml/backup_rules.xml` (excluir todo).
  - Criterio: RNF-07: "zonas e historial no viajan en copias de seguridad en la nube".
  - Prueba: `lint` sin errores nuevos. Revisión del manifiesto.
  - Depende: nada.

- [x] **Paso 4. Solo direcciones de la red local** — hecho: `./gradlew testDebugUnitTest assembleDebug` → BUILD SUCCESSFUL, 28 pruebas, 0 fallos (`LocalHostTest` 4 nuevas); `./gradlew lint` → 0 errores. La única advertencia en los archivos tocados, `InsecureBaseConfiguration` en `network_security_config.xml`, ya existía y es esperada: el límite está en el código, en `LocalHost`. También se aceptan IPv6 de enlace local o únicas locales entre corchetes, porque así las puede reportar la búsqueda automática. Riesgo que queda: un nombre `.local` lo resuelve Android y no se revisa la IP resultante. Pendiente de probar en el celular.
  - Objetivo: el puente solo habla con IPv4 privadas o de enlace local, o con nombres `.local`; la IP manual se valida antes de guardarla.
  - Cierra: A-136, A-137.
  - Archivos: nuevo `esp32/LocalHost.kt` (validador puro); `esp32/HttpEsp32Bridge.kt` (validar antes de cada petición, también las direcciones descubiertas); `ui/screens/SettingsScreen.kt` (mensaje de error sin términos técnicos); comentario de `res/xml/network_security_config.xml`; nuevo `app/src/test/.../esp32/LocalHostTest.kt`.
  - Criterio: spec §6: "el tráfico sin cifrar solo se permite hacia la red local, la IP manual se valida antes de usarla".
  - Prueba unitaria: acepta `192.168.1.50`, `10.0.0.2`, `172.16.5.4`, `169.254.1.1`, `babe-cam.local`, `192.168.1.50:8080`; rechaza `google.com`, `8.8.8.8`, `172.32.0.1`, `a/b`, `x?y`, vacío.
  - Prueba manual: escribir `google.com` en Ajustes → error; la IP real de la cámara sigue funcionando.
  - Depende: nada.

- [x] **Paso 5. Respuestas con tamaño máximo y cancelación limpia** — hecho: `./gradlew testDebugUnitTest assembleDebug` → BUILD SUCCESSFUL, 32 pruebas, 0 fallos (`HttpLimitsTest` 4 nuevas). El tope y el helper de errores viven en el nuevo `esp32/HttpLimits.kt`; los `runCatching` que quedan en el puente envuelven llamadas de NSD que no suspenden. Revisado contra el firmware de la cámara (BabeDetector `acf843b`): `/status` ≈ 400 B y `/capture` ≈ 10–20 KiB, muy por debajo de los topes.
  - Objetivo: una placa defectuosa no puede llenar la memoria de la app, y detener la consulta no cuenta como fallo.
  - Cierra: A-138, A-139 (la parte del puente).
  - Archivos: `esp32/HttpEsp32Bridge.kt` (leer con tope: 16 KiB para JSON, 512 KiB para JPEG; dejar pasar `CancellationException`; registrar los errores de imagen); nuevo `app/src/test/.../esp32/HttpLimitsTest.kt`.
  - Criterio: spec §6: "las respuestas de los dispositivos tienen tamaño máximo".
  - Prueba unitaria: lectura bajo el tope → bytes completos; sobre el tope → error.
  - Depende: nada.

- [x] **Paso 6. Quitar el apagado indefinido de las alertas** — hecho: `./gradlew testDebugUnitTest assembleDebug lint` → BUILD SUCCESSFUL, 48 pruebas, 0 fallos, lint sin errores. La notificación permanente ya no tiene "Detener" y el servicio ya no atiende esa orden; Ajustes cambia el interruptor por un texto que explica la pausa con tiempo. Inicio y Ajustes avisan solo cuando Android tiene bloqueado el permiso. El valor guardado `notifications_enabled` de instalaciones viejas queda en el almacenamiento y se ignora. Pendiente la prueba manual.
  - Objetivo: no hay forma de dejar al bebé sin vigilancia sin límite de tiempo (aprobado en P4).
  - Cierra: A-24, A-25.
  - Archivos: `alerts/AlertNotifier.kt` (quitar la acción "Detener"); `service/MonitorService.kt` (quitar `ACTION_STOP`); `ui/screens/SettingsScreen.kt` y `ui/BabenitorApp.kt` (quitar el interruptor); `data/MonitorRepository.kt` y `data/AppPreferences.kt` (quitar `notificationsEnabled`).
  - Criterio: HU-12: "no existe pausa indefinida". HU-07 CA-4: el aviso "Las notificaciones están desactivadas: no recibirás alertas." sigue apareciendo cuando el permiso de Android está apagado.
  - Prueba: build. Manual: la notificación permanente ya no tiene "Detener"; con el permiso apagado aparece el aviso en Inicio.
  - Depende: nada. **Quita funcionalidad existente** (aprobado en P4).

### Bloque C — Historias Must (orden del backlog)

- [x] **Paso 7. HU-08: estado de Inicio con "Sin datos recientes" y hora** — hecho: `./gradlew testDebugUnitTest assembleDebug` → BUILD SUCCESSFUL, 54 pruebas, 0 fallos (`HomeStatusTest` 6 nuevas). `homeStatus` usa la misma regla de frescura que el motor (`freshCameraStatus` y `freshAudioTempStatus`), así que Inicio nunca muestra un dato que las alertas ignoran. La hora del último dato es la hora en que la placa tomó la lectura (llegada menos `age_ms`), no la de la respuesta. Formato: "Sin datos recientes (último dato: [hora])" en cada fila de esa placa, y "Última actualización: [hora]" al pie de la tarjeta; si una placa nunca respondió, solo "Sin datos recientes". El título pasa a "Habitación del bebé". Pendiente la prueba manual.
  - Objetivo: Inicio muestra la hora de la última actualización y, por dispositivo, "Sin datos recientes" + la hora del último dato.
  - Cierra: A-11, A-14, A-15.
  - Archivos: nuevo `ui/screens/HomeStatus.kt` (función pura que arma los textos de ubicación, temperatura y sonido); `ui/screens/HomeScreen.kt` la usa; se quitan "Buenas noches" y "Cuna · Habitación" fijos; nuevo `app/src/test/.../ui/screens/HomeStatusTest.kt`.
  - Criterio: HU-08 CA-1, CA-3 ("No detectado") y CA-4 ("Sin datos recientes" + hora del último dato).
  - Prueba unitaria: cámara con datos viejos → "Sin datos recientes" + hora; bebé no visible → "No detectado"; placa 2 caída → temperatura y sonido "Sin datos recientes"; lectura de temperatura `null` con la placa conectada → "Temperatura no disponible".
  - Prueba manual: apagar la placa 2 y mirar Inicio.
  - Depende: nada.

- [x] **Paso 8. HU-07: la notificación abre el detalle y muestra el tipo** — hecho: `./gradlew testDebugUnitTest assembleDebug lint` → BUILD SUCCESSFUL, 54 pruebas, 0 fallos, lint sin errores. Cada notificación lleva el id de su alerta con un `requestCode` propio y muestra el tipo como subtexto. `MainActivity` lee el id al abrirse (no al girar la pantalla) y en `onNewIntent`; la app pasa a Alertas, abre el detalle y marca la alerta como leída. La notificación permanente sigue abriendo Inicio. Pendiente la prueba manual.
  - Objetivo: al tocar una notificación se abre Alertas con el detalle de esa alerta; la notificación muestra el tipo.
  - Cierra: A-20, A-22.
  - Archivos: `alerts/AlertNotifier.kt` (extra con el id, `requestCode` por alerta, `setSubText(tipo)`); `MainActivity.kt` (leer el extra en `onCreate` y en `onNewIntent`); `ui/BabenitorApp.kt` y `ui/screens/AlertsScreen.kt` (abrir la pestaña y el detalle).
  - Criterio: HU-07 CA-1 (tipo y hora) y CA-3 ("la app abre el detalle de esa alerta").
  - Prueba: sin prueba unitaria (es navegación de Android). Manual: con la app cerrada, provocar dos alertas y tocar cada notificación → se abre el detalle correcto.
  - Depende: nada.

- [x] **Paso 9. HU-01: "Guardar" guarda la zona + pruebas de zonas** — hecho: `./gradlew testDebugUnitTest assembleDebug` → BUILD SUCCESSFUL, 59 pruebas, 0 fallos (`ZoneJsonTest` 3 y `ZoneRectTest` 2 nuevas). Se quita "Guardar cambios": el "Guardar" del diálogo guarda la zona en el momento y avisa "Zona «[nombre]» guardada.". Cambio respecto al plan: como borrar ya no tiene un segundo paso para arrepentirse, la papelera pide confirmación ("¿Eliminar «[nombre]»? Dejarás de recibir alertas de esta zona."). El JSON de zonas vive en `data/ZoneJson.kt`. Pendiente la prueba manual.
  - Objetivo: la zona queda guardada al tocar "Guardar", sin un segundo botón; contención y persistencia probadas.
  - Cierra: A-30, A-35.
  - Archivos: `ui/screens/ZonesScreen.kt` (guardar al confirmar y al eliminar; se quita "Guardar cambios"); `data/AppPreferences.kt` (sacar el JSON de zonas a funciones puras); nuevos `app/src/test/.../data/ZoneJsonTest.kt` y `app/src/test/.../model/ZoneRectTest.kt`.
  - Criterio: HU-01 CA-1 y CA-2: el cambio aplica de inmediato y las zonas siguen al cerrar y abrir la app.
  - Prueba unitaria: ida y vuelta del JSON; JSON dañado → lista vacía; `contains` en los bordes y fuera.
  - Prueba manual: crear, editar y borrar zonas; cerrar y abrir la app.
  - Depende: nada.

- [x] **Paso 10. HU-02: regla de zona segura y textos** — hecho: `./gradlew testDebugUnitTest assembleDebug` → BUILD SUCCESSFUL, 48 pruebas, 0 fallos (`AlertEngineTest` 15: 6 nuevas, 3 ajustadas). Cambio respecto al plan, por decisión del usuario (opción B): la alerta no exige que el bebé haya estado dentro; basta con que haya zonas seguras y el bebé, detectado, no esté en ninguna durante 3 s. Las zonas seguras cuentan como una sola: pasar de una a otra no es salir, y sale una sola alerta "El bebé salió de la zona segura" (detalle: "La cámara ve al bebé fuera de todas las zonas seguras."). Cada zona de riesgo da "Zona de riesgo: [nombre]" (detalle: "La cámara ve al bebé dentro de «[nombre]»."). La regla vive en `zoneConditions` (`alerts/AlertEngine.kt`) y la usa también la etiqueta "Revisar zona" de Inicio (`ui/screens/HomeScreen.kt`), que con dos zonas seguras salía siempre. Las claves cambian (`zona_fuera_segura`, `zona_riesgo_<id>`); el historial guardado no usa claves, así que no se pierde nada. Pendiente la prueba manual.
  - Objetivo: "salió de la zona segura" solo cuando el bebé estaba en una zona segura y ya no está en ninguna; textos literales.
  - Cierra: A-40, A-41.
  - Archivos: `alerts/AlertEngine.kt`, `app/src/test/.../alerts/AlertEngineTest.kt`.
  - Criterio: HU-02 CA-1 ("Zona de riesgo: [nombre]"), CA-2 ("El bebé salió de la zona segura"), CA-3 (sin falsa alarma dentro de la segura); spec §5.
  - Prueba unitaria: con dos zonas seguras y el bebé en una → sin alerta; pasa de segura a ninguna → una alerta; nunca estuvo en una segura → alerta igual (opción B); entra en riesgo → "Zona de riesgo: Ventana".
  - Prueba manual: 10 pruebas con el muñeco (≥ 8).
  - Depende: nada.

- [x] **Paso 11. HU-03 y HU-04: pruebas de sonido** — hecho: `./gradlew testDebugUnitTest` → BUILD SUCCESSFUL, 63 pruebas, 0 fallos (`AlertEngineTest` 4 nuevas). Las pruebas van del JSON de la placa a la alerta: `crying` → "El bebé está llorando", `loud` → "Sonido fuerte en la habitación", `quiet`, un valor desconocido o sin campo → sin alerta; audio con `age_ms` > 30 s o placa desconectada → sin alerta; llanto y sonido fuerte son eventos distintos. Sin cambios en el código de la app. Pendiente la prueba manual.
  - Objetivo: cubrir con pruebas el mapeo de `sound_state` a alertas.
  - Cierra: A-53.
  - Archivos: `app/src/test/.../alerts/AlertEngineTest.kt`.
  - Criterio: matriz §10 ("mapeo de `sound_state` a alerta"); HU-03 CA-2 y HU-04 CA-2 (sin falsa alarma).
  - Prueba unitaria: `loud` → "Sonido fuerte en la habitación"; `quiet` → sin alerta; audio con `age_ms` > 30 s → sin alerta.
  - Prueba manual: 10 grabaciones y 10 golpes (≥ 8).
  - Depende: nada.

- [x] **Paso 12. HU-06: alerta de temperatura fuera de rango** — hecho: `./gradlew testDebugUnitTest assembleDebug lint` → BUILD SUCCESSFUL, 67 pruebas, 0 fallos (`AlertEngineTest` 4 nuevas; una prueba vieja usaba 24 °C, temperatura de habitación, y ahora usa una corporal), lint sin errores. Rango en `TEMP_NORMAL_MIN_C` y `TEMP_NORMAL_MAX_C` (`alerts/AlertEngine.kt`), con los dos extremos dentro. La comparación usa el valor redondeado a un decimal, el que ve el cuidador, para que "37,5 °C" nunca alerte. Título "Temperatura fuera de rango: [valor] °C"; el detalle dice si está por encima o por debajo. Inicio pinta la temperatura en rojo si está fuera de rango; Ajustes muestra el rango en modo lectura. `docs/AUDIO_BOARD_API.md` ya habla de temperatura corporal y advierte que el firmware debe corregir la lectura de piel. Pendiente la prueba con el termómetro.
  - Objetivo: alertar cuando la temperatura corporal sale del rango fijo provisional de 36,5 a 37,5 °C.
  - Cierra: A-61. Actualiza la descripción de `temperature_c` en `docs/AUDIO_BOARD_API.md` (temperatura corporal, la app ya alerta): el nombre del campo no cambia.
  - Archivos: `alerts/AlertEngine.kt` (constantes `TEMP_NORMAL_MIN_C` y `TEMP_NORMAL_MAX_C`, comentadas "provisional, lo confirma el pediatra"; regla y clave); `ui/screens/SettingsScreen.kt` (rango en modo lectura); `docs/AUDIO_BOARD_API.md`; `app/src/test/.../alerts/AlertEngineTest.kt`.
  - Criterio: HU-06 CA-1 ("Temperatura fuera de rango: [valor] °C"), CA-2 (sin falsa alarma en el rango), CA-4 (`null` → "Temperatura no disponible", sin alerta).
  - Prueba unitaria: 38,1 → alerta con "38,1 °C"; 36,5 y 37,5 → sin alerta; `null` → sin alerta; datos viejos → sin alerta.
  - Prueba manual: comparar con un termómetro (±0,5 °C).
  - Depende: firmware del ESP32 #2. **Riesgo:** el MLX90614 mide la piel sin contacto, y la piel suele estar por debajo de 36,5 °C. Si el firmware no corrige la lectura, habrá falsas alarmas: hay que calibrarlo en la prueba con el termómetro.

- [x] **Paso 13. Contrato de movimiento de la cámara** — hecho: `./gradlew testDebugUnitTest assembleDebug` → BUILD SUCCESSFUL, 70 pruebas, 0 fallos (`Esp32JsonTest` 3 nuevas). `CameraStatus` lleva `abnormalPosture`, `fall` y `abnormalMotion` (falsos si no llegan); `face_down=true` cuenta como `abnormal_posture`. Nuevo `docs/CAMERA_BOARD_API.md` con las rutas `/info`, `/status` y `/capture` y los tres campos. Falta que el firmware los envíe.
  - Objetivo: leer `abnormal_posture`, `fall` y `abnormal_motion` de `/status`; `face_down` cuenta como `abnormal_posture` mientras el firmware no lo envíe.
  - Cierra: A-04.
  - Archivos: `esp32/Esp32Integration.kt` (`CameraStatus`); `esp32/Esp32Json.kt`; nuevo `docs/CAMERA_BOARD_API.md` (rutas y campos de la cámara, con los tres nuevos, aprobados en P2); `app/src/test/.../esp32/Esp32JsonTest.kt`.
  - Criterio: spec §2, fila del ESP32 #1.
  - Prueba unitaria: los tres campos presentes; ausentes → `false`; solo `face_down=true` → `abnormal_posture=true`.
  - Depende: firmware del ESP32 #1 (la app queda lista antes).

- [x] **Paso 14. HU-13: posición anormal** — hecho: `./gradlew testDebugUnitTest assembleDebug lint` → BUILD SUCCESSFUL, 74 pruebas, 0 fallos (`AlertEngineTest` 4 nuevas o reescritas, `AlertCategoryTest` 2 nuevas), lint sin errores. La regla vive en `safetyConditions` (`alerts/AlertEngine.kt`), que usan el motor y el aviso rojo de Inicio. Título "Posición anormal del bebé"; si el bebé está boca abajo, el detalle lo dice. La categoría `BocaAbajo` pasa a `PosicionAnormal` con la marca `safety`; el historial guardado con `BocaAbajo` se sigue leyendo (`AlertCategory.fromStored`). El canal "Bebé boca abajo" se borra y lo reemplaza "Seguridad del bebé", que suena como alarma. Los textos de la pausa ahora dicen que las alertas de seguridad y de desconexión siguen activas, y la tarjeta "Boca abajo" de Alertas pasa a "Seguridad". Pendiente la prueba con el muñeco y el firmware.
  - Objetivo: alerta "Posición anormal del bebé" con el evento de postura anormal, en un canal de seguridad que salta la pausa.
  - Cierra: A-70, A-74.
  - Archivos: `alerts/AlertEngine.kt`; `model/Models.kt` (la categoría `BocaAbajo` pasa a `PosicionAnormal`); `alerts/AlertNotifier.kt` (canal "Seguridad del bebé"; se borra el canal viejo); `data/AppPreferences.kt` (el historial guardado con `BocaAbajo` se sigue leyendo); `ui/screens/HomeScreen.kt`, `ui/screens/AlertsScreen.kt` y `ui/components/Components.kt` (textos e íconos); `app/src/test/.../alerts/AlertEngineTest.kt`.
  - Criterio: HU-13 CA-1, CA-2 (sin falsa alarma) y CA-3 (sin datos → "Sin datos recientes", sin alerta).
  - Prueba unitaria: evento → alerta con `bypassPause`; sin evento → nada; cámara vieja o desconectada → nada.
  - Prueba manual: 10 pruebas con el muñeco (≥ 8).
  - Depende: paso 13; firmware para la prueba manual.

- [x] **Paso 15. HU-14: caída** — hecho: `./gradlew testDebugUnitTest assembleDebug` → BUILD SUCCESSFUL, 76 pruebas, 0 fallos (`AlertEngineTest` 2 nuevas). `fall` → "Posible caída del bebé" (categoría `Caida`, de seguridad: canal "Seguridad del bebé" y salta la pausa). Es la primera de `safetyConditions`, así que el aviso rojo de Inicio la muestra antes que las otras. Pendiente de probar con el dispositivo.
  - Objetivo: alerta "Posible caída del bebé" con el evento `fall`.
  - Cierra: A-71.
  - Archivos: `alerts/AlertEngine.kt`, `model/Models.kt` (categoría `Caida`), `ui/components/Components.kt`, `app/src/test/.../alerts/AlertEngineTest.kt`.
  - Criterio: HU-14 CA-1 y CA-2.
  - Prueba unitaria: `fall` → alerta (salta la pausa); sin `fall` → nada; datos viejos → nada.
  - Depende: paso 13. **Pendiente de probar con el dispositivo.**

- [x] **Paso 16. HU-15: movimiento anormal** — hecho: `./gradlew testDebugUnitTest assembleDebug` → BUILD SUCCESSFUL, 79 pruebas, 0 fallos (`AlertEngineTest` 3 nuevas). `abnormal_motion` → "Movimiento anormal del bebé: revísalo" (detalle: "La cámara ve movimientos bruscos y repetidos que no paran."), categoría `MovimientoAnormal`, de seguridad. Una prueba revisa que ningún texto de las tres alertas de seguridad contenga "convuls". Pendiente de probar con el dispositivo.
  - Objetivo: alerta "Movimiento anormal del bebé: revísalo" con `abnormal_motion`, sin la palabra "convulsión" ni ningún diagnóstico.
  - Cierra: A-72.
  - Archivos: `alerts/AlertEngine.kt`, `model/Models.kt` (categoría `MovimientoAnormal`), `ui/components/Components.kt`, `app/src/test/.../alerts/AlertEngineTest.kt`.
  - Criterio: HU-15 CA-1 y CA-2.
  - Prueba unitaria: evento → alerta (salta la pausa); sin evento → nada; ningún texto de la alerta contiene "convuls".
  - Depende: paso 13. **Pendiente de probar con el dispositivo.**

- [x] **Paso 17. HU-10: desconexión por tiempo y textos** — hecho: `./gradlew testDebugUnitTest assembleDebug` → BUILD SUCCESSFUL, 38 pruebas, 0 fallos (`DeviceAlertsTest` 7 nuevas; se quitó la prueba de `AlertEngine.ownsKey`, que ya no existe). Cambios respecto al plan: la regla vive en un archivo propio, `alerts/DeviceAlerts.kt`, y no en `AlertTracker`, que sigue solo con deduplicación y pausa; el puente no cambió (su conteo de fallos solo decide el estado que se muestra). Además (acordado al revisar BabeDetector): si la placa responde pero `age_ms` pasa de 30 s (`STALE_AFTER_MS`, cuando el motor deja de usar los datos), sale "Dispositivo de [...] sin datos recientes: el monitoreo de [...] no está activo." con la misma clave, así que no se duplica con la desconexión. Una placa que no respondió desde que empezó la vigilancia se reporta a los 20 s (`SEARCH_GRACE_MS`). Textos confirmados por el usuario. Pendiente la prueba manual.
  - Objetivo: alerta cuando una placa pasa 15 s sin datos (también si nunca respondió desde que arrancó la app), y aviso al reconectarse, con los textos de la spec adaptados a las placas reales (P1).
  - Cierra: A-80, A-81, A-82, A-83, A-86 (la parte de desconexión).
  - Archivos: `alerts/AlertTracker.kt` (constante `DISCONNECTED_AFTER_MS = 15_000`, provisional; regla por `lastSeenAtMillis`); `data/MonitorRepository.kt` (`handleDeviceLinks` sale de aquí); `esp32/HttpEsp32Bridge.kt` (el conteo de fallos deja de decidir la alerta); `app/src/test/.../alerts/AlertTrackerTest.kt`.
  - Textos: "Dispositivo de cámara desconectado: el monitoreo de ubicación y movimiento no está activo." · "Dispositivo de sonido y temperatura desconectado: el monitoreo de sonido y temperatura no está activo." · "Dispositivo de [cámara / sonido y temperatura] conectado de nuevo". Se confirman al empezar el paso.
  - Criterio: HU-10 CA-1 y CA-2.
  - Prueba unitaria: 14 s sin datos → nada; 15 s → una alerta; vuelve → aviso de reconexión; placa nunca vista tras el tiempo de gracia → alerta.
  - Prueba manual: apagar y encender cada placa.
  - Depende: paso 2.

- [x] **Paso 18. HU-10 CA-3: el celular sale de la red** — hecho: `./gradlew testDebugUnitTest assembleDebug` → BUILD SUCCESSFUL, 42 pruebas, 0 fallos (`DeviceAlertsTest` 4 nuevas, 2 ajustadas). Cambio respecto al plan: no se usa `ConnectivityManager`. Sin el Wi-Fi de la casa ninguna placa puede responder, así que la regla "ninguna placa responde" (en `alerts/DeviceAlerts.kt`) cubre los dos casos de P9 con el mismo texto y sin código de Android nuevo. Cuando las dos placas callan sale una sola alerta "Sin conexión con Babenitor" (detalle: "El celular no se comunica con ningún dispositivo: el monitoreo no está activo. Revisa que el celular esté conectado al Wi-Fi de la casa."); una alerta de placa que pasa a "Sin conexión" no genera un "conectado de nuevo" falso; al volver sale "Conexión con Babenitor recuperada" (texto nuevo, por confirmar). Inicio ya mostraba "Sin conexión con Babenitor" en lugar del estado; la notificación permanente ahora dice lo mismo. Pendiente la prueba manual.
  - Objetivo: si el celular no está en Wi-Fi o no responde ninguna placa, se muestra "Sin conexión con Babenitor" y sale una sola notificación con ese texto, no dos de dispositivo (P9).
  - Cierra: A-84.
  - Archivos: `esp32/HttpEsp32Bridge.kt` (estado del Wi-Fi del celular con `ConnectivityManager`, que ya está disponible por `ACCESS_NETWORK_STATE`); `alerts/AlertTracker.kt` (la regla); `ui/screens/HomeScreen.kt`; `app/src/test/.../alerts/AlertTrackerTest.kt`.
  - Criterio: HU-10 CA-3: "Sin conexión con Babenitor" en lugar del último estado.
  - Prueba unitaria: sin Wi-Fi → una alerta "Sin conexión con Babenitor" y ninguna de dispositivo; con Wi-Fi y una placa caída → alerta de esa placa.
  - Prueba manual: apagar el Wi-Fi del celular.
  - Depende: paso 17.

### Bloque D — Should y Could

- [ ] **Paso 19. HU-05: escuchar en vivo (Should)**
  - Objetivo: "Escuchar" reproduce `/audio` del ESP32 #2 hasta "Detener", sin guardar nada; las alertas siguen activas.
  - Cierra: A-110, A-111.
  - Archivos: `esp32/Esp32Integration.kt` y `esp32/HttpEsp32Bridge.kt` (stream con `AudioTrack` de la plataforma, sin archivos); `model/Models.kt` (`LIVE_AUDIO_SUPPORTED`); `ui/BabenitorApp.kt` y `ui/screens/HomeScreen.kt` (texto de HU-05 CA-3 sin red); prueba del lector de cabecera WAV.
  - Criterio: HU-05 CA-1 a CA-4; texto "El audio en vivo solo está disponible conectado al Wi-Fi de la casa."
  - Prueba unitaria: la cabecera WAV válida se lee y una inválida se rechaza.
  - Prueba manual: escuchar, detener y comprobar que no queda ningún archivo.
  - Depende: **firmware**. `/audio` no existe y su formato está "not agreed" en `AUDIO_BOARD_API.md` §3; hay que acordarlo antes de empezar. Si no cabe en una sesión, se parte en dos (reproducción / UI).

- [x] **Paso 20. HU-11: intervalo para volver a alertar (Should)** — hecho: `./gradlew testDebugUnitTest assembleDebug` → BUILD SUCCESSFUL, 84 pruebas, 0 fallos (`AlertTrackerTest` 5 nuevas, 1 ajustada). `REALERT_AFTER_MS = 60_000` (provisional) en `alerts/AlertTracker.kt`: si el mismo evento termina y vuelve antes de 60 s desde su última notificación, se agrupa y no se notifica. Solo cuentan las notificaciones entregadas, así que una alerta retenida por la pausa nunca se agrupa (CA-4); la que se notifica al reanudar sí inicia el intervalo. **Cambio respecto al plan, por confirmar:** las alertas que saltan la pausa (seguridad y desconexión) tampoco se agrupan. Si no, una placa que se cae otra vez justo después de "conectado de nuevo" quedaría como conectada para el cuidador, y una segunda caída no sonaría. `docs/AUDIO_BOARD_API.md` lo explica. Pendiente la prueba manual.
  - Objetivo: el mismo evento no vuelve a notificarse antes de 60 s, aunque el estado parpadee.
  - Cierra: A-91.
  - Archivos: `alerts/AlertTracker.kt` (`REALERT_AFTER_MS = 60_000`, provisional), `app/src/test/.../alerts/AlertTrackerTest.kt`.
  - Criterio: HU-11 CA-1 a CA-4: agrupar nunca oculta una alerta que no se entregó.
  - Prueba unitaria: llanto → tranquilo → llanto en 10 s → 1 notificación; después de 61 s → 2; llanto + zona → 2 notificaciones.
  - Prueba manual: llanto continuo de 2 min → una sola notificación.
  - Depende: paso 2.

- [ ] **Paso 21. HU-12: duraciones en constante y "Reanudar" en Inicio (Could)**
  - Objetivo: las duraciones de pausa viven en una constante con nombre, e Inicio permite reanudar.
  - Cierra: A-101, A-106.
  - Archivos: `model/Models.kt` (`PAUSE_OPTIONS_MINUTES = listOf(15, 30, 60)`, provisional); `ui/screens/AlertsScreen.kt`; `ui/screens/HomeScreen.kt`; `data/MonitorRepository.kt` (el mensaje al pausar dice "La alerta de boca abajo sigue activa." y ya no es completo: desde el paso 2 la desconexión tampoco se pausa; dejarlo en el texto obligatorio "Alertas en pausa hasta [hora]").
  - Criterio: HU-12 CA-1 a CA-3.
  - Prueba: build. Manual: pausar 15 min, reanudar desde Inicio y esperar la reanudación automática.
  - Depende: paso 2.

### Bloque E — Quitar lo que Sobra (aprobado)

- [x] **Paso 22. Cámara: fuera de Inicio, una foto en Zonas** — hecho: `./gradlew testDebugUnitTest assembleDebug` → BUILD SUCCESSFUL, 32 pruebas, 0 fallos. `CameraImage.kt` pasa a `CameraSnapshot`: una petición a `/capture` al abrir Zonas, otra cuando la cámara vuelve a estar disponible y otra por cada toque de "Actualizar foto" (deshabilitado mientras carga); si falla, se conserva la foto anterior. Inicio ya no pide imágenes; "Sin conexión con Babenitor" sigue saliendo por el banner de conexión. Pendiente la prueba manual con el monitor serie.
  - Objetivo: Inicio no pide imágenes; Zonas pide una foto de `/capture` al abrir y otra con "Actualizar foto".
  - Cierra: A-05, A-06, A-07.
  - Archivos: `ui/components/CameraImage.kt` (una petición por apertura o por toque); `ui/screens/HomeScreen.kt` (se quita `CameraPreviewCard`; el estado queda en texto); `ui/screens/ZonesScreen.kt`.
  - Criterio: spec §2 ("`/capture` solo se pide cuando Zonas está abierta"), §8 (sin video en vivo).
  - Prueba: build. Manual: en el monitor serie del ESP32-CAM, con Inicio abierto no llegan peticiones de imagen, y en Zonas llega una al abrir y una por toque.
  - Depende: P3. **Quita funcionalidad existente** (la vista "EN VIVO" de Inicio).

- [ ] **Paso 23. Código muerto y pruebas de plantilla**
  - Objetivo: quitar lo que no se usa.
  - Cierra: A-143, A-144, A-54 (`humidity` y `sound_db` dejan de leerse; `crying` se conserva por compatibilidad con el firmware).
  - Archivos: `esp32/Esp32Integration.kt`, `esp32/Esp32Json.kt`, `data/MonitorRepository.kt`, `model/Models.kt` (`Zone.rule`; las zonas guardadas se siguen leyendo), `ui/components/Components.kt`, `ui/screens/ZonesScreen.kt`, `data/AppPreferences.kt`; se borran `app/src/test/.../ExampleUnitTest.kt` y `app/src/androidTest/.../ExampleInstrumentedTest.kt`.
  - Criterio: sin cambios de comportamiento.
  - Prueba: todas las pruebas siguen pasando; `ZoneJsonTest` lee zonas guardadas con `rule`.
  - Depende: pasos 9 y 13.

- [ ] **Paso 24. Bajas restantes**
  - Objetivo: textos técnicos solo en "Ajustes avanzados", la UI solo habla con el repositorio, sin carreras en el descubrimiento y sin errores tragados en el notificador.
  - Cierra: A-132, A-139 (la parte del notificador), A-141, A-142.
  - Archivos: `ui/screens/SettingsScreen.kt` (sección plegable "Ajustes avanzados"); `data/MonitorRepository.kt` (exponer `probe` y la foto); `ui/BabenitorApp.kt` y `ui/components/CameraImage.kt`; `esp32/HttpEsp32Bridge.kt` (`@Volatile`); `alerts/AlertNotifier.kt` (registrar el motivo).
  - Criterio: RNF-06; spec §1 (flujo puente → repositorio → pantallas).
  - Prueba: build + pruebas. Manual: Ajustes sin palabras técnicas fuera de "avanzados".
  - Depende: nada.

### Bloque F — Opcional

- [ ] **Paso 25. HU-09: historial de 24 h**
  - Objetivo: el historial guarda y muestra solo las alertas de las últimas 24 h, de la más reciente a la más antigua.
  - Cierra: A-121.
  - Archivos: `data/MonitorRepository.kt` y `data/AppPreferences.kt` (podar al guardar y al cargar); función pura de filtro y orden con prueba; `ui/screens/AlertsScreen.kt` ("Hoy" y "Ayer" calculados con la hora actual).
  - Criterio: HU-09 CA-1 a CA-3 (P7).
  - Prueba unitaria: una alerta de 25 h no aparece ni se guarda; el orden es de la más reciente a la más antigua; lista vacía → "No hubo alertas en las últimas 24 horas."
  - Depende: nada.

### Pruebas manuales sin paso de código

Se hacen en el teléfono de pruebas cuando estén los pasos del bloque C:

- A-21 / RNF-01: notificación con el celular bloqueado y la app cerrada, en menos de 10 s (10 eventos cronometrados).
- A-131 / RNF-04: 30 min continuos sin perder comunicación, con la pantalla apagada (que el Wi-Fi no se duerma).
- A-135 / RNF-09: forzar el cierre del proceso y comprobar que el servicio vuelve sin error de servicio en primer plano.
- A-26: con "No molestar" activado, ver si suena el canal de seguridad.

### Pendiente fuera de este repo

- `Babenitor-Doc`: spec §2, columna "Dispositivo": el micrófono está en el ESP32 #2 (P1). Spec §5 y HU-10: textos de desconexión adaptados (paso 17). Acta RNF-07: quitar el servidor en la nube. Acta RF-12: el historial vuelve como opcional (P7). Spec §8 y acta RNF-07: quitar "zonas e historial no viajan en copias de seguridad en la nube", o decir que sí viajan, porque el usuario decidió mantener la copia (paso 3 descartado). Spec §5 y HU-02 CA-2: la alerta "El bebé salió de la zona segura" sale aunque el bebé nunca haya estado dentro (decisión del paso 10, opción B).
