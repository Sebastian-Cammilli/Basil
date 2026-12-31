# Basil on Google Play

What to upload, and suggested answers for Play Console. The answers describe what Basil 3.0 does; you sign them, so read
each one. Console wording changes: if a question differs, answer from `docs/privacy.html`, which describes the same behaviour.

## 1. Build

```
./build.sh                    # checks, tests, APK for GitHub
play/build_bundle.sh          # out/Basil-3.0-play.aab for Google Play (needs sdk/bundletool.jar)
```

The Play version is the same code without `USE_EXACT_ALARM`: Play allows that permission only for alarm, timer and calendar
apps. Basil asks once for "Alarms & reminders" instead; without it, timers ring on time while Basil is running and may be a few
minutes late when it is closed.

## 2. Signing

Decided: Google makes and keeps the **app signing key** (the default in Play App Signing). Bundles are signed with a separate
**upload key**, which is never committed and which Google can reset if it is lost:

```
BASIL_UPLOAD_KEYSTORE=/path/basil-upload.keystore BASIL_UPLOAD_ALIAS=upload BASIL_UPLOAD_PASS=... play/build_bundle.sh
```

So the Play version can't be installed over an APK signed with the old key (2.5 and earlier). Moving is: export a backup in the
old app, uninstall, install from Play, import the backup (`UpgradeTest.moveByBackup`). For GitHub, download the signed universal
APK from Play Console (App bundle explorer → Downloads): it has the same signature as the Play version.

## 3. Account

- **Personal or organisation:** Google's account rules list health apps among those that need an organisation account, with
  medical and human-research apps as the examples. Whether a meal planner that uses Health Connect counts isn't clear from the
  public pages. Ask Play Console support before you pay for or verify an account.
- **Personal accounts created after 13 November 2023** need a closed test with at least 12 testers opted in for 14 days in a row
  before production.

## 4. Privacy policy

Play needs a public web address with the same text the app shows. `docs/privacy.html` is made from `assets/privacy_*.txt` by
`tools/make_privacy.py`. To publish it: GitHub → Settings → Pages → Deploy from a branch → `main`, `/docs`. The address is then
`https://sebastian-cammilli.github.io/Basil/privacy.html`.

## 5. Store listing

Texts and pictures in English and Italian are in `fastlane/metadata/android/`. Category: Food & Drink. Play also shows a contact
e-mail address publicly: use one you're happy to publish. The last paragraph of the description (not a medical device) is required.

## 6. App content

| Form | Suggested answer |
|---|---|
| App access | All functions available without a login |
| Ads | No ads |
| Target audience | 18 and over (calorie and weight goals aren't meant for children) |
| Content rating | No to violence, sex, gambling, user interaction and purchases; the app doesn't share location with other users |
| Government, financial, news | No |
| Health apps | Nutrition and weight management. Not a medical device, no human research |

### Data safety

"Collected" means sent off the phone, even if you never see it.

| Data | Answer |
|---|---|
| Approximate location | Collected: sent to OpenStreetMap's search service when the user taps "Find shops near me". Optional, for app functionality. The transfer is started by the user, which Google lists as an exception to "shared" |
| Health and fitness | The developer receives none. It leaves the phone only for a WebDAV server or backup place the user chooses, and through Android's own backup |
| Barcodes, recipe links | Sent to Open Food Facts or the recipe's website on request; not linked to a person |
| Everything else | Not collected |
| Encrypted in transit | Location and barcodes: yes (https). WebDAV: https, except to a private-network address the user confirms. If you count sync as collection, answer No here |
| Deletion | No accounts. Data is deleted in the app or by uninstalling |

### Health Connect

| Permission | Reason |
|---|---|
| Read steps, active calories, exercise | Show the day's activity and, if the user turns it on, adjust the day's calorie target |
| Read weight | Keep the weight chart and calorie target up to date without typing |
| Read hydration | Show the water logged today across all apps |
| Write hydration, nutrition | Send water and meals logged in Basil to the user's other health apps |

Google may ask for a short screen recording: Nutrition → Galaxy Watch and Samsung Health → connect, then log a meal.

### Exact alarms

`SCHEDULE_EXACT_ALARM`: kitchen timers the user starts from a recipe step. Off by default; the user allows it in system settings.

## 7. Test on a phone before production

Use the internal test track: install from Play, start a timer with "Alarms & reminders" off and on, change language in Settings,
connect Health Connect, scan a barcode, find nearby shops, add the widget, and import a backup from 2.5.
