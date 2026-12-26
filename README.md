# Donut AMP

Donut-themed donation alerts for Minecraft Java **26.4** (Fabric, client side).

**Build status:** the core (amounts, queue, settings, webhook, WebSocket, alert drawing) is compiled and tested.
The thin Fabric layer in `src/client` has been checked against Fabric's published 26.4 sources but has
**not yet been compiled against Minecraft or run in game**. The first build is the real check.

## 1. Build the jar

**On GitHub (nothing to install):** create a repository, upload the *contents* of this folder, including the
hidden `.github` folder, open the **Actions** tab, and download `donut-amp-jar` from the finished run.

**On your PC:** install JDK 25, then run `./gradlew build` (Windows: `gradlew.bat build`).
The first run downloads Gradle and Minecraft. The jar is `build/libs/donut-amp-1.0.0.jar`.

If the build fails, copy the first `error:` lines and send them to whoever is helping you.

## 2. Install

1. Install Fabric Loader 0.20.1 or newer for Minecraft 26.4 (https://fabricmc.net/use/installer/).
2. Put **Fabric API** for 26.4 and `donut-amp-1.0.0.jar` in your `mods` folder.
3. Start the game and join a world.

## 3. Try it

| Command | What it does |
|---|---|
| `/donutamp test small` / `medium` / `mega` | Test alert for each tier |
| `/donutamp test 12.50 Steve` | Test alert with your own amount and name |
| `/donutamp settings` (or **O**) | Settings screen with test buttons |
| `/donutamp status` | Connection state and queue length |
| `/donutamp reload` | Re-read the config file and reconnect |
| `/donutamp skip` (or **K**) | End the current alert |
| `/donutamp clear` | Drop all waiting alerts |

Keys can be changed under Options > Controls. Test alerts are always labelled as tests.

First-run checklist: all three tiers appear; text and donuts are sharp and not garbled; sounds play;
**K** skips; settings are still there after a restart.

## 4. Settings: `config/donutamp.json`

| Key | Default | Meaning |
|---|---|---|
| `mediumFrom` | 5 | Below this is a small alert |
| `fullscreenFrom` | 20 | This and above takes over the screen |
| `smallSeconds` / `mediumSeconds` / `fullscreenSeconds` | 5 / 7 / 9 | How long each stays |
| `fullscreenEnabled` | true | If false, big donations use the medium banner |
| `soundsEnabled` / `volume` | true / 0.8 | Sound (also follows your game's volume) |
| `animation` | FULL | `REDUCED` = fades only, no particles, shake or flash |
| `animationSpeed` | 1.0 | 0.5 to 2 |
| `screenShake` / `screenFlash` | true / true | Turn the flash off if flashing bothers you or viewers |
| `fullscreenOpacity` | 0.96 | 1 hides the game completely |
| `baseCurrency` | GBP | Currency the thresholds are in |
| `exchangeRates` | {} | e.g. `{"USD": 0.75}`; a currency without a rate always shows as small |
| `webhookEnabled` / `webhookPort` / `webhookToken` | true / 8787 / random | Local endpoint |
| `websocketEnabled` / `websocketUrl` / `websocketToken` | false / "" / "" | Optional outgoing connection |

**Never show this file on stream.** Anyone with the token and access to your PC can create alerts.

## 5. Connecting real donations

No donation service is built in. Whatever you use has to deliver this JSON:

```json
{ "id": "payment-123", "username": "Player123", "amount": "2.00", "currency": "GBP" }
```

`id` is optional but stops retries showing twice (remembered until the game closes). Add `"test": true` for tests.

* **Webhook:** `POST http://127.0.0.1:8787/donation` with header `X-DonutAMP-Token: <webhookToken>`
  (or `Authorization: Bearer <token>`). It only accepts connections from your own PC. Replies: 200 queued or
  duplicate, 400 bad data, 401 bad token, 429 queue full (retry later).
* **WebSocket:** set `websocketUrl` to a `wss://` server (`ws://` only for localhost) that sends one event per text message.

Try the webhook while the game runs:

```
python3 tools/send_event.py <path to>/config/donutamp.json Steve 25
```

That sends a **test**; `--real` is for money actually received.

Streamlabs, StreamElements, Ko-fi, Tebex and similar use their own formats, so each needs a small bridge
program that checks the payment with that service and forwards the JSON above. Cloud services cannot reach
`127.0.0.1` directly. Do not expose the port to the internet.

## 6. Behaviour worth knowing

* Alerts play one at a time in arrival order. Up to 200 can wait; the queue is lost if the game closes.
* They pause while a menu is open or the HUD is hidden (F1). Chat does not pause them.
* A full-screen alert blocks your view while the game keeps running. Press **K**, or turn it off in risky play.
* Donor names are shown as sent (formatting codes stripped, 24 characters). There is no profanity filter.

## 7. Project layout

```
src/main/java/dev/donutamp/core/    plain Java: parsing, tiers, queue, connections, config, AlertRenderer
src/client/java/dev/donutamp/client/ Fabric layer: HUD hook, commands, keys, sounds, settings screen
src/main/resources/                 textures, font atlases, sounds, mod metadata
tools/                              tests, preview renderer, asset generator, test sender
```

Run the tests with `GSON=/path/to/gson.jar sh tools/run-tests.sh`.

Art and sounds are generated by `tools/make_assets.py` (needs Pillow, NumPy, ffmpeg and Poppins Bold).
The font is Poppins, SIL Open Font License (`assets/donutamp/POPPINS-OFL.txt`).
