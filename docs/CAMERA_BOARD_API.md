# Camera board: API for the Babenitor app

This is the contract between the Babenitor Android app and the first ESP32
(ESP32-CAM, `BabeDetector`). It sees where the baby is and how it is lying.
The app implements its side in `HttpEsp32Bridge.kt` and `Esp32Json.kt`.

The audio and temperature board follows the same pattern: see
`AUDIO_BOARD_API.md` for the network, Wi-Fi setup and timeout details, which
are the same for both boards.

## 1. Network and discovery

- Plain **HTTP on port 80** in the home Wi-Fi. No server, cloud or MQTT.
- mDNS hostname `babe-cam` (`http://babe-cam.local/`), service
  `_babenitor._tcp` on port 80 with the TXT record `type=camera` (required)
  and `fw=<version>` (optional).
- If discovery fails, the user can type the board's IP in Ajustes.

## 2. Routes

### `GET /info`

```json
{"type":"camera","name":"babe-cam","fw":"0.1"}
```

`type` must be `"camera"`. The app's "Probar" button checks it.

### `GET /status`

The latest result. The app polls it **every second**. Keep it fast: return the
last stored result and do not run the model during the request.

```json
{"present":true,"x":0.512,"y":0.430,"confidence":0.91,
 "posture":"face_up","posture_conf":0.83,"face_down":false,
 "abnormal_posture":false,"fall":false,"abnormal_motion":false,
 "near_edge":false,"outside_crib":false,"age_ms":800}
```

| Field | Type | Required | Meaning |
|---|---|---|---|
| `present` | bool | yes | The camera sees the baby. `false` shows "No detectado" and never raises a zone alert |
| `x`, `y` | number | yes | Baby position, 0..1 of the whole frame (0,0 is the top left corner). Zones are compared against it |
| `confidence` | number | no | Detection confidence, 0..1 |
| `posture` | string | no | `"face_up"`, `"face_down"` or anything else ("Sin determinar"). Shown in Inicio |
| `posture_conf` | number | no | Posture confidence, 0..1 |
| `face_down` | bool | no | The baby is face down. Also counts as `abnormal_posture` |
| `abnormal_posture` | bool | no | **Event:** unnatural posture (HU-13) |
| `fall` | bool | no | **Event:** possible fall (HU-14) |
| `abnormal_motion` | bool | no | **Event:** sudden, repetitive and sustained movement (HU-15) |
| `near_edge` | bool | no | The baby is near the edge of the frame. Shown as "cerca del borde" |
| `outside_crib` | bool | no | Read but not used by the app; zones decide this |
| `age_ms` | integer | yes | Milliseconds since this result was computed |

Missing booleans count as `false`. Other fields are ignored.

**The board decides** when an event is happening: postures, fall height and how
long a movement must last are set in the firmware, not in the app. Report an
event as `true` while it lasts and `false` when it ends; debounce it on the
board so one bad frame does not raise an alert.

How the app uses the events:

| Field | Alert | During a pause |
|---|---|---|
| `abnormal_posture` (or `face_down`) | "Posición anormal del bebé" | Not held back |
| `fall` | "Posible caída del bebé" | Not held back |
| `abnormal_motion` | "Movimiento anormal del bebé: revísalo" | Not held back |

The app never calls a movement a seizure ("convulsión") or gives a diagnosis.

If `age_ms` is over **30 000**, or the board stopped answering, the app ignores
the data for alerts and shows "Sin datos recientes".

### `GET /capture`

One JPEG of the room, at most 512 KiB. The app asks for it only when the Zonas
screen opens and when the user taps "Actualizar foto". There is no live video
and the app does not store the picture.
