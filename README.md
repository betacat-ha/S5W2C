# S5W2C
S5W2C is an Android application as a Socks5 proxy server. It receives requests from LAN clients through WiFi, and forwards them to the targets through mobile data (Cellular).

![](img/procedure.png)

![](img/screenshot.png)

## Language

S5W2C follows the Android language by default and falls back to English. Use **App language** in S5W2C settings to choose English, Simplified Chinese, Traditional Chinese (Hong Kong), or the system default. On Android 13 or later, the selection also appears in Android’s app language settings.

## Updates

Use **Check for updates** in S5W2C settings to check GitHub Releases and view the release notes. Enable **Check for updates on startup** to check automatically when opening the app. The release dialog opens the signed APK download in a browser.

Both checks use the selected **Update channel**. **Release** is the default and follows stable releases. **Pre-release** checks GitHub prereleases with versioned tags such as `v2.1.0-rc.1`. **Nightly** checks GitHub prereleases with versioned Nightly tags such as `v2.1.0-nightly.20261202`. Each check looks for builds in the selected channel that are newer than the installed version. Release assets use the same naming convention across channels, for example `S5W2C-v2.1.0-rc.1.apk`.

## Background operation

- Start the proxy in S5W2C, then allow notifications on Android 13 or later to see the running status and Stop action in the notification shade.
- Edit Android Quick Settings to add the S5W2C tile. In S5W2C settings, use **Add home screen widget** to pin the widget, or add it from the launcher's widget picker. Both controls display the service state and can start or stop the proxy.
- The **Notifications** switch opens Android notification settings. On Android 16 QPR2 and later, **Live Activity** asks Android to promote the running proxy notification when notifications are enabled.
- The foreground service keeps running when the app screen closes or is removed from Recents. Android can restart it after reclaiming its process.
- Turn on **Start on boot** in S5W2C settings to restore the proxy after reboot and unlock if you left it enabled. The switch is off by default and takes effect immediately. Stopping the proxy before reboot keeps it off.

## Use Case
Some destination addresses or network protocols are forbidden when using WiFi or Ethernet, but available when using mobile data. S5W2C can be used to bypass these limitations in such cases.

## Limitations
1. S5W2C does not support IPv6 target addresses and Bind requests.
2. Tun2socks is not implemented in S5W2C to handle requests from other applications on the device itself. An alternative solution is to use V2rayNG as a Socks5 client.
