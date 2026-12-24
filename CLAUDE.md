# Live debugging on the phone

The phone is a Pixel 8 Pro, connected with Android wireless debugging. The computer runs WSL2.

- `adb` is not on the PATH. Use `~/Android/Sdk/platform-tools/adb`. Never search `/` for it: the Windows mounts make that take minutes.
- `adb mdns services` finds nothing from WSL2, so ports have to be given or scanned.

## Connect

1. Run `adb devices -l`. If the phone is listed, skip the rest.
2. Wireless debugging uses two different ports:
   - The pairing port and 6-digit code are in the "Pair device with pairing code" dialog. They stop working when the dialog closes, so pair straight away.
   - The connection port is on the main Wireless debugging screen. It can change when wireless debugging is restarted.
3. If this computer was paired before, try connecting without pairing first.
4. Pair: `adb pair IP:PAIRING_PORT CODE`. `protocol fault (couldn't read status message)` with the port refusing connections means the dialog was closed or the code expired: ask for a new one.
5. Connect: `adb connect IP:CONNECTION_PORT`. The first try right after pairing can fail; run it again.

If only the pairing port was given, find the connection port (under a minute):

```
python3 -I - IP <<'PY'
import asyncio, sys
async def main():
    limit = asyncio.Semaphore(400)
    async def check(port):
        async with limit:
            try:
                _, writer = await asyncio.wait_for(asyncio.open_connection(sys.argv[1], port), 1)
                print(port)
                writer.close()
            except Exception:
                pass
    await asyncio.gather(*(check(p) for p in range(30000, 50001)))
asyncio.run(main())
PY
```

## Build, install, look

From the repository root:

```
./gradlew assembleDebug
adb -s IP:PORT install -r app/build/outputs/apk/debug/app-debug.apk
adb -s IP:PORT shell am start -n com.arring/.MainActivity
adb -s IP:PORT exec-out screencap -p > shot.png
```

Check that the installed build is current before judging the rendering: `adb shell dumpsys package com.arring | grep lastUpdateTime`. The ring goes on the left hand; a hint asking for the right hand means an old build.

Placement problems and how to measure them are in `KNOWN_WEAK_SPOTS.md`.
