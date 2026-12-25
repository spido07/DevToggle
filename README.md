# DevToggle

Fingerprint-protected switch for Android developer settings. Unlock once with your
fingerprint and Developer options turn on; then pick what you need:

- **USB debugging**
- **Wireless debugging** (Android 11+)
- **Stay awake while charging**
- **Quick Settings tile**: tap, fingerprint, USB debugging is on. Tap again to turn it off.
- **USB unplug = off**: pulling the USB cable turns wireless debugging, USB debugging and
  Developer options OFF and locks the app (needs this switch on). It never turns anything on. Taking the phone off a wall or
  wireless charger does not count. While Developer
  options are on, a small notification shows that this watch is active (Android needs it
  to hear the unplug).
- **Auto-off**: debugging turns itself off after 1, 5, 10, 15, 30 or 60 minutes
  (your choice; can be disabled). Android may fire it a few minutes late, at most about 10.
  A reboot does not lose the timer

No root, no Shizuku, no other app. Only a one-time adb command.
Works on Android 8.0 or newer, any brand.

## Animations

Switching something sends the app's accent colour over the screen from the switch, with a
moving line drawing: brackets opening, a plug joining its socket, a signal rising, the sun
coming up, a plug pulled out, a clock hand going round. Switching off plays it backwards on
a dark ground. Tap to skip. All of it is drawn in code (`WaveFx.kt`), so it works on every
supported Android version. The switches themselves are rendered in Blender (`tools/switch.py`).

## One-time setup

1. **Enable USB debugging this one last time.** Settings > About phone >
   tap **Build number** 7 times (where it is depends on the brand, see below).
   Then Settings > Developer options > turn on **USB debugging**.
2. **Install the APK** from the [Releases](../../releases) page.
3. **Grant the permission** from a PC with
   [platform-tools](https://developer.android.com/tools/releases/platform-tools)
   (connect by USB, accept the "Allow USB debugging?" prompt on the phone):

   ```
   adb shell pm grant com.devtoggle.app android.permission.WRITE_SECURE_SETTINGS
   ```

4. Open DevToggle and tap **Unlock with fingerprint**.
5. Optional: add the **Dev Debug** tile in Quick Settings (edit / pencil button).

The grant survives app updates as long as the APK is signed with the same key.
If you uninstall the app, repeat step 3.

## Phone brand notes

| Brand | Build number is under | Extra step |
| --- | --- | --- |
| Samsung | About phone > Software information | If **Auto Blocker** is on (Security and privacy), turn it off for the setup: it blocks APK installs from outside the store and USB commands. |
| Xiaomi / Redmi / POCO | About phone > tap **MIUI / OS version** | Also turn on **USB debugging (Security settings)** in Developer options, or `pm grant` fails. It needs a Mi account and SIM. |
| OnePlus / Oppo / Realme | About device > Version | Some ColorOS builds also need **Disable permission monitoring** in Developer options before `pm grant` works. |
| Vivo / iQOO | About phone > Software version | None known. |
| Pixel / Motorola / Nothing | About phone | None. |

Wireless debugging only turns on while the phone is connected to Wi-Fi.
Every switch shows the value read back from the system, so if a phone refuses a
change, the app shows it.

## Why the adb step is needed

These switches live in `Settings.Global`. Android lets an app write there only with
`WRITE_SECURE_SETTINGS`, which a normal install cannot request. `adb pm grant` is the
one sanctioned way to grant it without root.

## Security

Anyone with USB debugging on your phone can read a lot from it. DevToggle asks for a
fingerprint before turning Developer options on (while they are already on, the app
opens without it), and auto-off turns debugging back off.
Turning debugging **off** needs no fingerprint.

## Building

There is no Gradle wrapper in the repository. GitHub Actions installs Gradle 8.11.1 and
builds the signed APK (`.github/workflows/build.yml`). Push a tag like `v1.0` to publish
a release with the APK attached.

### Signing key

All releases must be signed with the **same** key, or an update will not install over
the old app (and uninstalling loses the adb grant). Store the key as repository secrets:

| Secret | Value |
| --- | --- |
| `DEVTOGGLE_KEYSTORE_BASE64` | the `.p12` file, base64-encoded |
| `DEVTOGGLE_KEYSTORE_PASSWORD` | its password |

Create one (the alias must be `devtoggle`):

```
openssl req -x509 -newkey rsa:4096 -nodes -keyout key.pem -out cert.pem -days 10000 -subj "/CN=DevToggle"
openssl pkcs12 -export -in cert.pem -inkey key.pem -name devtoggle -out release.p12
```

Keep `release.p12` and its password safe and out of git.
