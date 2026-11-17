# Wallpaper Rotator

A tiny Android app (no dependencies, ~600 lines of Java) that rotates your home and lock screen wallpaper on a schedule.

- Downloads a random safe-for-work wallpaper from [Wallhaven](https://wallhaven.cc) (General category; the manga topics also search Anime, and girls and sexual tags are always excluded) for topics you choose (Steam games, Japanese style, ...), or from a Wallhaven search / wallpaper link you paste.
- Minimum resolution is configurable (default 2560x1440). Oversized files (over ~25 MP, a side over 8000 px, or over 15 MB) are skipped.
- After each change it deletes the older downloads (keeps the newest N, default 1).
- Runs through Android's JobScheduler (any network incl. mobile data, default every 12 hours; hours or minutes, Android minimum 15 min). No background service, no wakelocks between runs.
- The schedule is re-registered when you open the app or after a reboot or update.

## Build

Needs the Android SDK build-tools and a platform, JDK 17+, and `adb`.

```sh
ANDROID_HOME=~/Library/Android/sdk ./build.sh [adb-device-serial]
```

This signs with the standard Android debug key and installs on the connected device.

## Notes

- Uses Wallhaven's public API without a key, so results are always safe-for-work. Please respect their terms and rate limits.
- Android Battery Saver blocks background network for apps; a scheduled job still gets network while it runs, but "Force stop" in Settings cancels the schedule until you open the app again.
- Minimum Android 8.0 (API 26).
