# Garage Home and Garage Player for Android TV

A native home screen and an IPTV player for Android TV, made for and tested on two Sony BRAVIA TVs (ATV3, Android 9, 2 GB RAM). Other Android TVs may work, but the TV guide, inputs, picture settings and sleep timer open Sony's own apps. It needs no root and no Vetro.

![Garage Home on a Sony BRAVIA](docs/garage-home-android-tv.jpg)

- **Home, Live and Apps**, with your apps, Continue watching, TV inputs and a Today row (weather, news, holiday, exchange rates).
- **A 3D glass gear gate**: a light shifts gear as you move. Keys 1–5 open your first five apps, 0 reopens the last one.
- **Hold OK on an app** to move it, lock it with a PIN or see its info.
- **Side panel** (OK on the clock): forecast, search, volume, notifications, sleep timer, picture and settings.
- **Your channels**: favourites from Garage Player, one press away.
- **Safe screen**: three crashes within two minutes open a plain list with your apps, Settings and the way back to Google's home.

## Garage Player

Plays your own M3U playlist or Xtream login. It comes with no channels.

![The TV guide in Garage Player](docs/garage-player-guide.jpg)

- **Set it up from your phone**: scan the QR code on the TV and type the address there. The page needs the code on the screen and is only open while that code is showing.
- **Channel list with live preview**, folders, favourites, search by typing or voice, and a TV guide grid.
- **Colour keys**: red favourite, green guide, yellow voice search (audio and subtitles while watching), blue picture size.
- **Small window**: keep watching in a corner while you use other apps.
- **Glass menus** that blur the live picture behind them.

It uses Android's own media player, so formats depend on the TV.

## Install

Needs macOS, Node 18+, JDK 17, and the Android command-line tools with `platforms;android-36`, `build-tools;36.0.0` and `platform-tools`.

1. On the TV, turn on **Developer options** and **USB debugging** (network debugging on port 5555).
2. `cp garage.env.example garage.env` and set `SONY_TV=<tv-ip>:5555`.
3. `./build-home.sh` for Garage Home and `./build-player.sh` for Garage Player. Accept the debugging prompt on the TV. `--no-install` only builds.

For another TV, put its address in front of any script: `SONY_TV=<tv-ip>:5555 ./build-home.sh`.

The first build creates `garage-tv.keystore`. Keep it, because updates need the same key, and never commit it.

The script gives Garage Home two permissions: reading TV listings (Continue watching, channels) and notification access, used only to count them. Weather, news, holidays (Albania) and rates come from public services; the weather location comes from the TV's IP address unless you choose a city.

## Make it the default home

Google's launcher outranks installed apps, so it has to be switched off:

```bash
adb -s <tv-ip>:5555 shell pm disable-user --user 0 com.google.android.tvlauncher
```

To undo it, use the same command with `pm enable com.google.android.tvlauncher`, or on the TV choose **Settings > Apps > Android TV Home > Enable**. Do this before uninstalling Garage Home. Leave `com.google.android.tvrecommendations` on: it shows the notifications panel.

## Debloat (Sony only)

`./debloat.sh` lists what it would turn off, `--apply` does it and `--restore` turns everything back on. Nothing is uninstalled, and each TV gets its own undo list.

Turn USB debugging off when you are done.

## Samsung TVs

This is separate from the Samsung (Tizen) version, which lives in [garage-home](https://github.com/zerodevb/garage-home).

## License

PolyForm Noncommercial 1.0.0. See [LICENSE](LICENSE).

Garage Player includes two libraries under their own MIT licence: [pako](https://github.com/nodeca/pako) and [QR Code Generator for JavaScript](http://www.d-project.com/) by Kazuhiko Arase.
