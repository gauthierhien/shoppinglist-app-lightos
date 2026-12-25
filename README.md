# Shopping List

A shopping list: what is left to buy at the top, what you already picked up checked off below.

<p align="center">
  <img src="screenshots/1-list.png" width="32%" alt="The list, grouped by category">
  <img src="screenshots/2-add.png" width="32%" alt="Adding a product, with favorites suggested while typing">
  <img src="screenshots/3-purchased.png" width="32%" alt="Purchased products, struck through at the bottom">
</p>

Not on the Light Tool Library yet. In the meantime, you can [build it from source](#build-from-source).

## What it does

- **One list.** Products to buy at the top. Tap one to check it off: it moves down, struck through. CLEAR removes everything you bought in one tap.
- **Categories, if you want them.** Group the list by aisle or by shop. Create, rename, reorder or delete them in Settings, set a default one, or pick one when you add a product. Without categories, the list stays a single list.
- **Favorites.** Mark the products you buy often as favorites, from a product's screen. They are suggested as you type, with their category, and one tap adds them.
- **Share it with one other phone, if you want.** In Settings, Sharing, show a code on one Light Phone and scan it with the other: both phones then keep the same list, categories and favorites. Off by default.
- **Nothing more.** No account, no reminders, no notifications.

## Privacy

Your list, categories and favorites are stored on your phone, in the tool's folder (visible in the Light Tool Manager, so they are part of its backups). There is no account, no analytics and no tracking.

As long as sharing is off, which is the default, the tool makes no network request at all.

### Sharing

When you share the list, the two phones exchange it through a small relay run by the developer of this tool on Cloudflare's free Workers plan. Its code is in [`relay/`](relay/).

- **End-to-end encrypted.** The share code holds a random list id and a random 256-bit key. The list is encrypted on the phone with AES-256-GCM before it leaves; the relay only ever stores that encrypted copy and can't read it. The key never leaves the two phones (it is kept in the tool's private storage, not in the folder the Tool Manager backs up).
- **No account.** The relay knows a list only by its random id and a token derived from the key. It keeps nothing else: no phone number, no name, and its code writes no logs (Workers logs are turned off).
- **Short-lived.** A shared list nobody wrote to for 180 days is deleted from the relay. STOP on either phone deletes the list from the relay and ends sharing on both phones; the code stops working, and each phone keeps its copy of the list.
- **Anyone with the code can see and change the list.** Show it only to the person you share with.

The tool asks for `INTERNET` and `ACCESS_NETWORK_STATE` (talking to the relay, sending changes made offline once the connection is back) and `CAMERA` (scanning the share code).

## Build from source

You need JDK 17 and the Android SDK, with `JAVA_HOME` and `ANDROID_HOME` set.

```bash
./gradlew :tool:testDebugUnitTest :tool:assembleDebug
```

The APK is written to `tool/build/outputs/apk/debug/`. To put it on a Light Phone III, see [sideloading](docs/sideloading).

## Built with the Light SDK

Shopping List is a community tool for LightOS, not made by Light. Its code is in [`tool/`](tool); the relay used for sharing is in [`relay/`](relay). The rest of this repository is the [Light SDK](https://github.com/lightphone/light-sdk) it is built against; to make your own tool, start there.

## License

MIT, see [LICENSE](LICENSE).
