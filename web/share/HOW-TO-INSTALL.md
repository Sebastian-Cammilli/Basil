# Basil on iPhone

Basil for Android is an APK, which iPhones can't run. This folder holds the iPhone version: the same app (recipes, planner, shopping list, kitchen, nutrition) rebuilt as an installable offline web app. Backups move between the two: export on one, import on the other.

What's in here:

| Item | What it is |
|---|---|
| `basil-iphone/` | The app itself: a folder of web files. Any web server can share it. |
| `serve.py` | A tiny server to share it over a hotspot, tethering or Wi-Fi. Needs Python 3. |
| `Start Basil server (Mac).command` / `(Windows).bat` | Double-click versions of `serve.py --https`. |
| `ios-wrapper/` | An Xcode project that wraps the same app as a real iOS app (.ipa), for tools that install .ipa files. |

---

## Option A: share it over tethering (no Mac, no Apple account)

You need: a computer with Python 3, and the iPhone on the same network as the computer. The network can be the computer's hotspot, the iPhone's Personal Hotspot, or any Wi-Fi.

**Why https matters.** iOS only lets a Home Screen web app work **offline** (and use the camera and location) when it was installed over **https**. Over plain http it installs, but it won't open once the computer is gone. So use the https steps; they take a couple of minutes once.

### 1. Start the server
- **Mac:** double-click `Start Basil server (Mac).command`. If macOS blocks it, right-click → Open, or run `python3 serve.py --https` in Terminal.
- **Windows:** double-click `Start Basil server (Windows).bat`. It needs Python from python.org; for https it also needs OpenSSL (Git for Windows includes it).
- **Linux:** `python3 serve.py --https`

It prints the addresses to use, for example:
```
1. http://bantas-macbook.local:8000/basil-ca.crt   (once: install the certificate)
2. https://bantas-macbook.local:8443/              (open the app, then Share → Add to Home Screen)
```
**Use the name ending in `.local` if Safari opens it.** It stays the same when the computer's IP address changes, so Basil keeps its data across installs and updates. Macs always have such a name; on Windows and Linux it depends on the setup, and the server also prints number addresses (like `172.20.10.3`) to use instead.

### 2. Trust the certificate on the iPhone (once)
1. In **Safari** on the iPhone, open address 1. Tap **Allow** to download the configuration profile.
2. Open **Settings → General → VPN & Device Management**, tap **Basil local CA**, then **Install**.
3. Open **Settings → General → About → Certificate Trust Settings** and turn on **Basil local CA**.

This certificate was made on your computer just now and only identifies that computer. You can remove it any time in the same Settings pages.

### 3. Install the app
1. In Safari, open address 2. Basil loads.
2. Tap **Share** (the square with an arrow) → **Add to Home Screen** → **Add**.
3. Open Basil from the Home Screen once while still connected, so it can store itself on the phone.

After that, Basil opens without the computer or any internet connection. Barcode lookups (Open Food Facts) and the nearest-shop finder still need internet.

### Updating
Run the server again with the new version and open Basil from the Home Screen while connected. It picks up the new files by itself.

**Keep the same address.** iOS keeps each web app's data under its exact address. With the `.local` name this is automatic. With a number address, a different IP next time counts as a different app with empty data: use **Sync** (below) or **Settings → Backup → Export / Import** to carry data over.

### Just trying it?
`python3 serve.py` without `--https` serves plain http on port 8000. That's fine for a look, but it won't work offline after you disconnect.

---

## Sync between the iPhone and Android

The same server keeps one shared copy of Basil's data, so both phones stay in step over the hotspot. There's no cloud account involved.

1. Start the server as above. It prints a line like `Sync with Basil on Android: … http://172.20.10.3:8000/dav/`.
2. **Android:** Basil → Settings → Sync & backup. Enter that address and leave user and password empty. Confirm "Use plain http?" for your network once. Then use **Upload** to send your data and **Restore** to get the iPhone's.
3. **iPhone:** Basil → Settings → Sync & backup → **Sync now**. Turn on **Sync by itself** and it syncs whenever Basil opens or closes while the server is reachable.

If only one phone changed, sync just copies its data across. If both changed, Basil merges them record by record: food logged on one phone and groceries ticked on the other simply combine, and settings merge setting by setting. It only asks when the *same* thing changed on both phones (for example both edited this week's plan). Then you choose which phone wins those items; everything else is still merged. The server keeps the last 20 versions in `sync/history/`, so a wrong choice can be undone by importing one of those files.

The first sync between two phones after installing 2.3 has no shared starting point yet, so Basil asks once. After that, merging is automatic.

To protect it with a password: `python3 serve.py --https --sync-password something`. Enter the same password on both phones.

## Reminders on iPhone

iPhone web apps can't send notifications by themselves. Instead, set the reminders in **Settings → Reminders** (evening "what's on tomorrow", dinner, advance prep), then tap **Add this week to Calendar**. iOS offers to add the events, each with an alert. Add them again after changing the plan. The .ipa version (Option C) sends real notifications instead.

## Import a recipe from any website (Shortcut)

Safari doesn't let Basil read other sites, but the Shortcuts app can. Make this once:

1. Open **Shortcuts** → **＋**. Name it **Copy for Basil**.
2. In its settings (ⓘ), turn on **Show in Share Sheet** and accept **Safari web pages**.
3. Add the action **Run JavaScript on Web Page** and replace its code with:
   ```js
   var s = [...document.querySelectorAll('script[type="application/ld+json"]')]
     .map(x => '<script type="application/ld+json">' + x.textContent + '</scr' + 'ipt>').join('');
   completion(s || (document.title + '\n' + document.body.innerText));
   ```
4. Add **Copy to Clipboard**.
5. Add **Show Notification**: "Recipe copied: open Basil → Recipes → ＋ → Import → Paste".
   - In the .ipa version, use **Open URLs** with `basil://import` instead. Basil then opens straight into the editor.
6. The first time it runs, allow it to run scripts. If it isn't allowed, check **Settings → Apps → Shortcuts → Advanced → Allow Running Scripts**.

Then, on any recipe page in Safari: **Share → Copy for Basil**, open Basil, **Recipes → ＋ → Import a recipe → Paste from clipboard → Import**.

---

## Option B: your colleague's sharing project

- **If it serves a folder of web files:** give it the `basil-iphone/` folder. Over https it installs and works offline exactly like Option A. Plain http has the limits described above.
- **If it installs .ipa files:** build one from `ios-wrapper/` (Option C) and hand them the .ipa.

---

## Option C: a real iOS app (.ipa)

You need a Mac with Xcode and an Apple ID.

1. `brew install xcodegen`
2. In `ios-wrapper/`, run `sh prepare.sh`. It copies `basil-iphone` into the project.
3. Run `xcodegen`, then `open Basil.xcodeproj`.
4. In **Signing & Capabilities**, pick your team (a free Apple ID works). Connect the iPhone and press **Run**, or use **Product → Archive** to export an .ipa.

Limits:
- **Untested build:** this project couldn't be built and tested here (it needs a Mac). Expect small Xcode fixes on the first build.
- **Free Apple ID:** the app expires after 7 days and must be re-installed. A paid developer account (€99/year) lasts a year and allows TestFlight.
- **Sideloading tools** (AltStore, Sideloadly and similar) sign the .ipa with your own Apple ID and have the same 7-day limit.

The app version adds real notifications (timers and the reminders above), the iPhone's own barcode scanner, the iOS share sheet for backups and lists, and `basil://import` links for the Shortcut. Its data is separate from the Safari install: use export and import to move it.

---

## What's different from Android

- **Same:**
  - recipes, planner and balanced suggestions
  - work lunches, leftovers and batch cooking
  - shopping list with shop prices, your own prices, split by aisle, and nearest/cheapest shop
  - kitchen with levels and the quick check, plus the freezer
  - nutrition log, targets, water, weight and quick-log chips
  - cook mode with timers
  - your own recipes and ingredients
  - Italian and English, themes
  - backup files that open on either phone, including passphrase-locked ones (the lock needs the https install or the .ipa)
- **Different:**
  - **Import from link:** paste the recipe text, or the page's source. Safari can't fetch other sites from inside the app.
  - **Barcode camera:** needs the https install. You can always type the number instead.
  - **Timers:** sound inside the app. Notifications only work in the .ipa version.
  - **Reminders:** go into Calendar (see above), or arrive as notifications in the .ipa version.
  - **Sync:** works through the Basil server over the hotspot, not WebDAV cloud services.
- **Not available on iPhone:** Health Connect and Galaxy Watch sync, and the home-screen widget.
