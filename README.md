# Garage Home for Android TV

A native home screen for Android TV, made for and tested on one TV: a Sony BRAVIA (ATV3, Android 9, 2 GB RAM). Other Android TVs may work, but the TV guide, inputs, picture settings and sleep timer open Sony's own apps. It needs no root and no Vetro.

![Garage Home on a Sony BRAVIA](docs/garage-home-android-tv.jpg)

- **Home, Live and Apps**, with your apps, Continue watching, TV inputs and a Today row (weather, news, holiday, exchange rates).
- **A 3D glass gear gate**: a light shifts gear as you move. Keys 1–5 open your first five apps, 0 reopens the last one.
- **Hold OK on an app** to move it, lock it with a PIN or see its info.
- **Side panel** (OK on the clock): forecast, search, volume, notifications, sleep timer, picture and settings.
- **Safe screen**: three crashes within two minutes open a plain list with your apps, Settings and the way back to Google's home.

## Install

Needs macOS, Node 18+, JDK 17, and the Android command-line tools with `platforms;android-36`, `build-tools;36.0.0` and `platform-tools`.

1. On the TV, turn on **Developer options** and **USB debugging** (network debugging on port 5555).
2. `cp garage.env.example garage.env` and set `SONY_TV=<tv-ip>:5555`.
3. `./build-home.sh`, and accept the debugging prompt on the TV. `--no-install` only builds.

The first build creates `garage-tv.keystore`. Keep it, because updates need the same key, and never commit it.

The script gives Garage Home two permissions: reading TV listings (Continue watching, channels) and notification access, used only to count them. Weather, news, holidays (Albania) and rates come from public services; the weather location comes from the TV's IP address unless you choose a city.

## Make it the default home

Google's launcher outranks installed apps, so it has to be switched off:

```bash
adb -s <tv-ip>:5555 shell pm disable-user --user 0 com.google.android.tvlauncher
```

To undo it, use the same command with `pm enable com.google.android.tvlauncher`, or on the TV choose **Settings > Apps > Android TV Home > Enable**. Do this before uninstalling Garage Home. Leave `com.google.android.tvrecommendations` on: it shows the notifications panel.

## Debloat (Sony only)

`./debloat.sh` lists what it would turn off, `--apply` does it and `--restore` turns everything back on. Nothing is uninstalled.

Turn USB debugging off when you are done.

## Samsung TVs

This is separate from the Samsung (Tizen) version, which lives in [garage-home](https://github.com/zerodevb/garage-home).

## License

PolyForm Noncommercial 1.0.0. See [LICENSE](LICENSE).
