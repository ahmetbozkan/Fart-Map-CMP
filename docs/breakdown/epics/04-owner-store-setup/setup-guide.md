# Setup guide: Play, RevenueCat and AdMob (Android)

> For the owner. Do the parts in order; each step says what you should see. Console menus were checked against the official help pages on 2026-12-25; labels move, so look for the nearest match. iOS comes later, with the paid Apple account.
>
> **Never paste a secret into chat, an issue or a commit:** the JSON key files, the RevenueCat `sk_` key, the webhook header and the keystore passwords. The ids in "Give to Claude" are safe to share.

| Part | What you get | Needs |
|---|---|---|
| 1. Accounts | the slow approvals running | nothing |
| 2. Dev app on Play | a build on the internal track | the Play account |
| 3. Dev products | 20 products and all-access | the payments profile and part 2 |
| 4. RevenueCat | the app can sell on dev | part 3; Google can take up to 36 hours |
| 5. AdMob | a real ad unit | nothing; the consent message needs the Privacy page online |
| 6. Try it | proof that it works | parts 2–4 |
| 7. Live app | the same for the real app | the app close to launch |

Part 5 doesn't depend on parts 2–4.

## 1. Accounts (start today)

- [ ] **Google Play developer account** at [play.google.com/console](https://play.google.com/console) (25 USD, once). A *personal* account must later run a closed test with **12 testers for 14 days in a row** before it may publish ([rule](https://support.google.com/googleplay/android-developer/answer/14151465)); the internal track used below doesn't count. An *organization* account skips that but needs a D-U-N-S number.
- [ ] **Line up 12 testers** with Android phones if the account is personal.
- [ ] **Payments profile:** Play Console → Settings → Payments profile → Create ([help](https://support.google.com/googleplay/android-developer/answer/7161426)). Legal name, real address and a bank account in the same country. The country can't be changed later. You need it to sell anything.
- [ ] **RevenueCat account** at [app.revenuecat.com](https://app.revenuecat.com), on the Pro plan, because webhooks need it. It's free below $2,500 of tracked revenue a month, then 1% ([pricing](https://www.revenuecat.com/pricing)).
- [ ] **AdMob account** at [admob.google.com](https://admob.google.com).
- [ ] **Read the names in part 3** and tell Claude about changes now. Names and texts can change later; **product ids never can**.

## 2. Dev app on Play

This app, "Fart Map Dev", is only for test purchases. It is never published.

- [ ] **Create the upload key** (once; the live app uses it too). In PowerShell:
  ```powershell
  & "C:\Program Files\Android\Android Studio\jbr\bin\keytool.exe" -genkeypair -v -keystore "$HOME\.fartmap\upload.jks" -alias upload -keyalg RSA -keysize 4096 -validity 10000
  ```
  Back up the file and its password, for example in a password manager.
- [ ] **Tell the build about it:** open `androidApp/secrets.properties` (never tracked) and fill these lines. Use forward slashes, because this file drops backslashes:
  ```properties
  RELEASE_STORE_FILE=C:/Users/<you>/.fartmap/upload.jks
  RELEASE_STORE_PASSWORD=
  RELEASE_KEY_ALIAS=upload
  RELEASE_KEY_PASSWORD=
  ```
- [ ] **Build the bundle** from an up-to-date `main`:
  ```powershell
  .\gradlew.bat :androidApp:bundleDevRelease "-Pfartmap.versionCode=2"
  ```
  You get `androidApp/build/outputs/bundle/devRelease/androidApp-dev-release.aab`. Every later upload needs a higher number.
- [ ] **Create the app:** Play Console → Create app. Name "Fart Map Dev", App, Free.
- [ ] **Upload it:** Test and release → Testing → Internal testing → Create new release → upload the `.aab`. Before you save, check that the package is `com.ahmetbozkan.fartmap.dev`: it can't be changed later. Then review and start the rollout. An internal test may start before the app's setup forms are filled in.
- [ ] **Testers:** on the same page, Testers tab → create an email list with the Google account of your test phone → Save. Open the **opt-in link** on that phone and accept. Products don't load without this.
- [ ] **Free test purchases:** Play Console → Settings → Monetization settings → License testing → select the same list → Save. Without it, you'd pay real money.

## 3. Dev products

In Play Console: Monetize with Play → Products.

### One-time products (20)
For each row: One-time products → **Create one-time product** → id, name, description → Next → purchase option id `buy`, type **Buy** → price (US base, let Play convert the rest) → **Activate**. The first Buy option is "backwards compatible" by itself; keep it that way, because RevenueCat's import needs it.

**Do `avatar_gas_monarch` first, alone,** and take it through parts 4 and 6 before you type the other 19. If a setting turns out wrong, only one id is used up: ids can't be reused.

| Done | Product id | Name | Description | USD |
|---|---|---|---|---|
| ☐ | `avatar_gas_monarch` | The Gas Monarch | Rules the room. Clears it too. | 0.99 |
| ☐ | `avatar_silent_ninja` | Silent Ninja | Strikes without a sound. Leaves a trace. | 0.99 |
| ☐ | `avatar_methane_astronaut` | Methane Astronaut | Powered by questionable fuel. | 0.99 |
| ☐ | `avatar_wind_wizard` | Wind Wizard | Summons gusts on command. Mostly on command. | 0.99 |
| ☐ | `avatar_chef_chili` | Chef Chili | Every recipe ends the same way. | 0.99 |
| ☐ | `avatar_toot_bot` | Toot-Bot 3000 | Fully automated emissions. | 0.99 |
| ☐ | `avatar_phantom_whiff` | Phantom Whiff | You can't see it. You know it's there. | 0.99 |
| ☐ | `avatar_backdraft_dragon` | Backdraft Dragon | Breathes fire. From the wrong end. | 0.99 |
| ☐ | `sound_trumpet_solo` | Trumpet Solo | A brassy announcement nobody asked for. | 0.99 |
| ☐ | `sound_motorboat` | Motorboat | Full throttle, no lifejacket. | 0.99 |
| ☐ | `sound_sad_balloon` | Sad Balloon | The party is over. Slowly. | 0.99 |
| ☐ | `sound_startled_duck` | Startled Duck | Quack? Quack. | 0.99 |
| ☐ | `sound_drumroll` | Drumroll Finale | Builds the suspense. Delivers. | 0.99 |
| ☐ | `sound_bathtub_bubbles` | Bathtub Bubbles | Blame the rubber duck. | 0.99 |
| ☐ | `sound_squeaky_chair` | Squeaky Chair Alibi | It was the chair. Obviously. | 0.99 |
| ☐ | `sound_foghorn` | Foghorn | Ships three harbours away heard it. | 0.99 |
| ☐ | `sound_rapid_fire` | Rapid Fire | Short bursts. Long consequences. | 0.99 |
| ☐ | `pack_starter` | Beginner's Gas Kit | Everything a rookie needs to be asked to leave. | 1.99 |
| ☐ | `pack_royal_court` | The Royal Court | Fit for a throne. Any throne. | 2.99 |
| ☐ | `pack_stealth_ops` | Stealth Ops | Deny everything. Blame the dog. | 2.99 |

The five free items get no product. Play Console no longer imports products from a CSV file.

### All-access (1 subscription, 2 plans)
- [ ] Subscriptions → Create subscription: id `all_access`, name "All-access".
- [ ] Add base plan `monthly`: Auto-renewing, Monthly, **$1.99** → Save → Activate.
- [ ] Add base plan `annual`: Auto-renewing, Yearly, **$14.99** → Save → Activate.
- [ ] No free trial, no offers, and not two subscriptions: then someone could pay for both.

## 4. RevenueCat (dev)

### Let RevenueCat read Play
- [ ] Google Cloud console → project **`fart-map-dev`** → APIs & Services → enable **Google Play Android Developer API**, **Google Play Developer Reporting API** and **Cloud Pub/Sub API**.
- [ ] IAM & Admin → Service Accounts → create `revenuecat-dev` with the roles **Pub/Sub Editor** and **Monitoring Viewer**. Then Manage keys → Add key → JSON.
- [ ] Play Console → Users and permissions → invite the service account's email, with access to Fart Map Dev only. Permissions: view app information, view financial data, manage orders and subscriptions, manage store presence ([RevenueCat's list](https://www.revenuecat.com/docs/service-credentials/creating-play-service-credentials)).
- [ ] RevenueCat → create the project "Fart Map" → add a **Play Store** app, package `com.ahmetbozkan.fartmap.dev` → upload the JSON. Then delete the file from your computer.
- [ ] Wait until its status says the credentials are valid. It can take **up to 36 hours**.
- [ ] In the same app's settings: **Connect to Google** → copy the topic. Then Play Console → Monetize with Play → Monetization setup → Real-time developer notifications → paste it, choose "Subscriptions, voided purchases, and all one-time products" → Save → Send test notification. This is how refunds arrive.

### Products
- [ ] Product catalog → Products → **Import** the Play products. Expect the one-time ids, `all_access:monthly` and `all_access:annual`.
- [ ] Set every one-time product to **non-consumable**. Otherwise RevenueCat uses the purchase up, and it could be bought again and again.
- [ ] Entitlements → New: identifier exactly **`all_access`** → attach `all_access:monthly` and `all_access:annual`, nothing else.
- [ ] Offerings → New: identifier **`default`**. Add one package per product: the two plans as Monthly and Annual, every other one with a custom identifier equal to its product id. The app sells only what is in here.
- [ ] Project settings → General → transferring purchases: **Transfer to new App User ID** (the default). Leave the separate sandbox behavior off.

### Connect our server
Do this **before** the app gets its key: the app registers every user at RevenueCat, and deleting an account must work there from the start.

- [ ] RevenueCat → API keys → **New secret API key**. If it asks for a version, pick **V1**, because our server uses that API. If only V2 is offered, stop and tell Claude.
- [ ] Google Cloud console → `fart-map-dev` → Security → Secret Manager → `REVENUECAT_API_KEY` → New version → paste → Add.
- [ ] GitHub → Actions → **Deploy backend** → Run workflow → `dev`. A new secret works only after a deploy.
- [ ] RevenueCat → Integrations → Webhooks → Add new configuration:
  - URL: `https://europe-west1-fart-map-dev.cloudfunctions.net/revenueCatWebhook`
  - Authorization header: the value of the secret `REVENUECAT_WEBHOOK_AUTH` in the same Secret Manager, whole, including `Bearer `
  - App: Fart Map Dev only. Environment: both.
- [ ] Send a test event. It should answer **200**. 401 means the header is wrong; 500 `rc_no_api_key` means the key or the deploy is missing.

### Give the app its key
- [ ] RevenueCat → API keys → copy the **public** key of Fart Map Dev (`goog_…`) into `androidApp/secrets.properties` as `REVENUECAT_SDK_KEY_DEV=`.

## 5. AdMob

- [ ] Apps → Add app → Android → not listed in a store yet → "Fart Map". Ads stay limited until the app is on Play and linked.
- [ ] Ad units → **Rewarded**, name "Unlock item (dev)", reward amount 1, reward item `unlock`.
- [ ] Give the app id and the ad unit id to Claude, and wait until that change is merged and deployed.
- [ ] Settings → **Test devices** → add your phone. Tapping your own real ads can get the account suspended.
- [ ] Open the ad unit → Advanced settings → Server-side verification → callback `https://europe-west1-fart-map-dev.cloudfunctions.net/admobRewardCallback` → **Verify URL** → Use verified URL → Save.
- [ ] Once the Privacy page is online (the form asks for its address): Privacy & messaging → European regulations → create and publish the message for the app. Without it, people in Europe get no ads.

## 6. Try it (after the first product, then again after all)

- [ ] Re-seed the dev catalog if that isn't done yet (`planning/OwnerTodo.md`, section A).
- [ ] On the test phone, install the dev app from Android Studio (`devDebug`). If products don't load, upload a new bundle that contains the key and install it from the opt-in link.
- [ ] Store tab: the item shows a price. If it shows a lock, the store gave no price: check the opt-in link, the offering and the credentials status.
- [ ] Buy it with "Test card, always approves". The item opens within a few seconds.
- [ ] Firebase console → `fart-map-dev` → Firestore → `user_entitlements/<your user id>`: the item is listed under `items`.
- [ ] Later, subscribe monthly. For license testers a month lasts **5 minutes** and a year **30**, with at most six renewals.

If the purchase goes through but the item stays locked, tell Claude. The server log then names the product id it didn't recognize.

## 7. Live app (closer to launch)

The same steps with other names. Don't switch it on early.

- Play app "Fart Map", package `com.ahmetbozkan.fartmap`, with the same product ids: Play ids only have to be unique [within one app](https://developers.google.com/android-publisher/api-ref/rest/v3/monetization.onetimeproducts). Signing and the first upload are in `planning/OwnerTodo.md`, section C.
- A second Android app in the same RevenueCat project, with its own service account in `fart-map-1a558`. Its products join the same entitlement and the same packages.
- Webhook, secrets and SDK key for prod only once Claude has put the RevenueCat functions into the prod deploy (`monetization-plumbing` chunk 7).
- Its own AdMob ad unit, with the `fart-map-1a558` callback address, and `app-ads.txt` once the app is listed.
- Play Console → App content: contains ads, uses the advertising id, Data safety.
- The [15% service fee](https://support.google.com/googleplay/android-developer/answer/10632485) enrolment, before the first sale.

## Give to Claude

| What | Value |
|---|---|
| Play account type (personal or organization) | |
| Dev bundle uploaded, products active (yes / no) | |
| RevenueCat test event answered 200 (yes / no) | |
| AdMob app id (`ca-app-pub-…~…`) | |
| AdMob rewarded ad unit id, dev (`ca-app-pub-…/…`) | |

None of these are secret.

## Not certain until tried
- Whether RevenueCat still offers V1 secret keys for new projects. Its docs don't say.
- How RevenueCat names a one-time product that has a purchase option. The app copes with `id:buy`; the server expects the plain id. This is why one product goes first.
- Where exactly RevenueCat puts the non-consumable setting (while creating or editing the product).
- Whether Play still wants a bundle with the billing library before it lets you create products. Part 2 comes first, so it doesn't matter here.
