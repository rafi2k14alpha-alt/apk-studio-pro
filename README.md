A18 Real Home Launcher - repair build

Open this entire project with Android Studio and build/install an APK. Do not convert index.html alone or wrap it in a generic WebView: native AndroidLauncher JS interface is required to list apps and show Android settings.

Repair notes:
- fixed CSS [hidden] display: none for modal/drawer; otherwise popup could obstruct controls all the time
- installed app icon data is delivered in JS batches instead of enormous single JS call
- native PackageManager queries MAIN + LAUNCHER, icons and launcher targets (not hidden/system-only apps)
- manifest includes QUERY_ALL_PACKAGES for broad installed-app visibility. Google Play restricts this permission: before distributing, evaluate policy and choose narrower <queries> where feasible.
- Theme picker prominent near clock and saved to localStorage
- Permissions popup: user taps home role / overlay settings, Android grants, not web HTML
- Android 11+ target. Split screen may not work, varies by device.

NOT built or tested on device in this environment.
