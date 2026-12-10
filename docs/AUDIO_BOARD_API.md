# Audio + temperature board: API for the Babenitor app

This is the contract between the Babenitor Android app and the second ESP32
(sound level, crying detection, the baby's body temperature). The app already implements
its side (`HttpEsp32Bridge.kt`, `Esp32Json.kt`), so a board that follows this
document shows up in the app with no app changes.

The camera board (`BabeDetector`, `babe-cam`) follows the same pattern and can
be used as a reference implementation (`src/main.cpp`: `startMdns()`,
`handleInfo()`, `handleStatus()`).

## 1. Network

- The board joins the home Wi-Fi (2.4 GHz) as a station. The phone talks to it
  directly over plain **HTTP on port 80**. There is no server, cloud or MQTT.
- Responses are JSON with `Content-Type: application/json`. Adding
  `Cache-Control: no-store` is recommended.
- The app sends `Connection: close` on every request, so keep-alive is not needed.

## 2. Discovery (mDNS)

The app finds the board without knowing its IP. Announce:

| Item | Value |
|---|---|
| Hostname | `babe-audio` (reachable as `http://babe-audio.local/`) |
| Service | `_babenitor._tcp`, port 80 |
| TXT record | `type=audio` (required), `fw=<version>` (optional) |

With the Arduino core:

```cpp
#include <ESPmDNS.h>

MDNS.begin("babe-audio");
MDNS.addService("http", "tcp", 80);
MDNS.addService("babenitor", "tcp", 80);
MDNS.addServiceTxt("babenitor", "tcp", "type", "audio");
MDNS.addServiceTxt("babenitor", "tcp", "fw", "0.1");
```

Call it again after every Wi-Fi (re)connection. If the TXT record is missing,
the app falls back to the service name starting with `babe-audio`. If
discovery fails, the user can type the IP by hand in the app's Ajustes screen.

## 3. Routes

### `GET /info`

Identifies the board. The app's "Probar" button uses it and checks `type`.

```json
{"type":"audio","name":"babe-audio","fw":"0.1"}
```

| Field | Type | Meaning |
|---|---|---|
| `type` | string | Must be `"audio"` |
| `name` | string | Board name, normally the mDNS hostname |
| `fw` | string | Firmware version |

### `GET /status`

The latest readings. The app polls it **every second**.

```json
{"temperature_c":24.6,"humidity":51.0,"sound_db":42.0,
 "sound_state":"quiet","crying":false,"age_ms":300}
```

| Field | Type | Required | Meaning |
|---|---|---|---|
| `temperature_c` | number or `null` | no | The baby's **body** temperature in °C (MLX90614, no contact). Omit or send `null` if the reading is not valid. |
| `humidity` | number or `null` | no | Relative humidity, %. |
| `sound_db` | number or `null` | no | Current sound level (dB, or a relative level; shown for information only). |
| `sound_state` | string | yes | `"quiet"`, `"crying"` or `"loud"`. Anything else means "not available". |
| `crying` | bool | no | `true` forces the crying state, whatever `sound_state` says. |
| `age_ms` | integer | yes | Milliseconds since these readings were taken. |

How the app uses it:

| `sound_state` | Shown as | Alert |
|---|---|---|
| `quiet` | Tranquilo | none (clears an active sound alert) |
| `crying` | Llanto | "El bebé está llorando" |
| `loud` | Sonido fuerte | "Sonido fuerte en la habitación" |

- **The board decides** when it is crying or too loud. The app applies no
  threshold to `sound_db`. Debounce on the board (for example, crying for a few
  seconds before reporting `crying`) so a single noise doesn't trigger an alert.
- An alert fires once when the state starts. It can fire again only after the
  state has changed to something else in between, and at least 60 s after the
  last time it fired (crying, quiet, crying within a minute gives one alert).
- If `age_ms` is over **30 000**, the app treats the data as stale and ignores it
  for alerts ("Sin datos recientes").
- Temperature is displayed on the Home screen. The app raises "Temperatura
  fuera de rango: [valor] °C" when the reading, rounded to one decimal, is
  outside **36.5 – 37.5 °C** (both ends are normal; provisional range, to be
  confirmed by the pediatrician). A `null` reading shows "Temperatura no
  disponible" and never alerts.
- The MLX90614 measures skin, which is usually below body temperature. If the
  firmware sends the raw skin reading, the app will alert all the time: the
  firmware must correct the reading (calibrate it against a thermometer).

### `GET /audio` (later, not agreed yet)

The live audio for the app's "Escuchar" button. Proposal: a WAV stream (16 kHz,
16-bit, mono) sent over HTTP with chunked transfer encoding until the client
disconnects. The app does not use this route yet. When it exists, the app turns
on `LIVE_AUDIO_SUPPORTED` in `Models.kt`.

### Wi-Fi setup (recommended)

To reuse `BabeDetector/tools/set_wifi.sh`, follow the camera's provisioning
contract. When no saved network connects, open an access point with the board
at `192.168.0.1`, and accept:

```
POST /update-creds
Content-Type: application/x-www-form-urlencoded

ssid=<url-encoded name>&password=<url-encoded password>
```

Reply `{"status":"ok"}`, then try the network. Save the credentials only if it
connects. Otherwise reopen the access point.

## 4. Timeouts and offline handling (app side)

| Setting | Value |
|---|---|
| Poll interval | 1 s while connected, 3 s while offline |
| Connect timeout | 2 s |
| Read timeout | 3 s |
| Offline after | 3 failed polls in a row (non-200, timeout or invalid JSON) |
| Max response size | 16 KiB for `/status` and `/info` (larger replies count as a failed poll) |

When the board has not answered for **15 s** (or never answered, 20 s after
monitoring started), the app raises "Dispositivo de sonido y temperatura
desconectado: el monitoreo de sonido y temperatura no está activo." If it answers
but `age_ms` is over 30 000, the app raises the same alert with "sin datos
recientes". When it is back, the app posts "Dispositivo de sonido y temperatura
conectado de nuevo". If neither board answers (for example, the phone left the
home Wi-Fi), the app raises a single "Sin conexión con Babenitor" alert instead
of one per board. These alerts are not held back by a pause. Keep
`/status` fast: return the last stored readings and don't measure during the
request.

## 5. Quick test from a computer on the same Wi-Fi

```bash
curl http://babe-audio.local/info
curl http://babe-audio.local/status
avahi-browse -rt _babenitor._tcp     # Linux: both boards should be listed
```
