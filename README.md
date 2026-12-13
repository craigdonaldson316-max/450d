# Canon 450D IR Remote

Android app that uses the phone's IR blaster to trigger a Canon EOS 450D (Rebel XSi),
imitating the Canon RC-1 remote.

## Getting the APK

1. Push this project to the `main` branch.
2. Open the **Actions** tab and wait for **Build APK** to finish (a few minutes).
3. Download `CanonIRRemote.apk` from the **Releases** page (the "Latest build" release),
   or from the run's **Artifacts** section.
4. Open the file on the phone and allow "install unknown apps" for your browser/files app.

## Using it

1. On the camera, press the drive mode button and choose the self-timer / remote control icon.
2. Point the top edge of the phone at the sensor on the front of the camera grip.
3. Tap **SHOOT** (or use the volume keys if enabled).

- **Immediate** fires straight away; **2 second delay** matches the RC-1 delay switch.
- **Intervalometer** sends a shot every N seconds, for a set number of shots or until stopped.
- **Advanced** lets you change the IR carrier frequency (default 32768 Hz; clamped to
  what the phone's blaster supports).

## How the signal works

Two bursts of 16 carrier pulses, separated by 7.33 ms (immediate) or 5.36 ms (2 s delay),
sent with `ConsumerIrManager`.

## Building locally

Open the folder in Android Studio (it creates the Gradle wrapper), or run
`gradle assembleDebug` with Gradle 8.7+ and JDK 17.
