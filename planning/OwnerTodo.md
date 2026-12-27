# Owner to-do

> The owner's checklist of work only a human can do: console setup, accounts, keys, devices. Each item says why it exists, what it blocks and how to do it. This file is the single list; owner *decisions* go to "Global open questions" in `docs/breakdown/OVERVIEW.md` or to the epic that needs them. Agents add new items here and never tick them; the owner ticks them, or tells an agent to.
>
> Ids: `dev` = Firebase project `fart-map-dev`, `prod` = `fart-map-1a558`. Android ids: `com.ahmetbozkan.fartmap.dev` (dev flavor) and `com.ahmetbozkan.fartmap` (prod). iOS bundle ids: the same two.

## How the pieces fit (read once)

- **Two Firebase projects, two app variants.** Every console step done for `dev` has a twin for `prod`. So far only `dev` is set up, so `prod` builds compile (CI injects configs) but nothing works against the prod backend yet. Section C is that twin.
- **Config files carry console state.** `google-services.json` and `GoogleService-Info-*.plist` are snapshots: after enabling a sign-in provider or adding a SHA, download them again, or the app keeps the old OAuth client ids. Never commit them. Put them in `~/.fartmap/` (names in the root `README.md`), run `bash scripts/inject-config.sh`, and update the matching GitHub secret (base64) so CI gets the same file:
  ```bash
  base64 -w 0 ~/.fartmap/google-services-dev.json | gh secret set GOOGLE_SERVICES_JSON_DEV   # Git Bash
  base64 -i ~/.fartmap/GoogleService-Info-dev.plist | gh secret set GOOGLE_SERVICE_INFO_PLIST_DEV   # macOS
  ```
- **SHA fingerprints = "which signing keys may use Google sign-in".** Google checks the APK's signing certificate against the SHA-1/SHA-256 you register. Every keystore is a different identity: the Windows debug keystore, the Mac debug keystore, your release upload key, and the Play App Signing key Google holds. Each one that should sign in needs its SHAs on the right Firebase app. Print the ones Gradle knows with `./gradlew :androidApp:signingReport`. A missing SHA shows up as Google sign-in failing with `DEVELOPER_ERROR` (code 10).
- **iOS has no SHA.** Google sign-in on iOS needs the plist's `CLIENT_ID` / `REVERSED_CLIENT_ID`. A build phase copies the reversed id into the app's URL schemes (STORY-01-02-03), so a re-downloaded plist is all it takes.

## A. Now: unblocks the current work

- [x] **CI minutes (issue #17).** Done 2026-11-25: the repo is public. GitHub Free gives a private repo 2,000 Actions minutes a month, and the macOS iOS job counts 10x, so about 26 CI runs use it all. Decide: make the repo public (unlimited free minutes), or trim CI and run iOS on your own Mac as a self-hosted runner. Until then, merge a PR whose `scripts/verify.sh --full` is green locally yourself.
- [x] **Dev catalog seed.** Profile creation on dev is rejected until the catalog exists (`write_rejected` in logs).
  1. `gcloud auth application-default login` (lets the script act as you, locally);
  2. `npm --prefix backend/functions run seed:catalog -- --project fart-map-dev`;
  3. fresh dev install → check that `users/{uid}` appears in the Firestore console.
- [x] **Windows: local dev configs.** Copy the re-downloaded dev configs into `~/.fartmap/` and run `bash scripts/inject-config.sh`, so local builds carry the Google OAuth client. The GitHub secrets only reach CI.

- [ ] **Re-seed the dev catalog (STORY-01-06-01).** The launch catalog (8 paid avatars, 9 paid sounds, 3 packs) reaches dev only through the seed. Same steps as the item above: `npm --prefix backend/functions run seed:catalog -- --project fart-map-dev`. Optionally re-run `seed:farts` too, so some map markers use paid sounds. Re-running is safe (upsert by id).

- [ ] **Review and seed the banned-term list (log-fart chunk 2).** `backend/moderation/banned-terms.json` holds the English list (slurs, explicit sexual terms, threats and self-harm; mild swearing deliberately left out), written by an agent. Read it in the PR and remove or add terms. Once the PR is merged and deployed: `npm --prefix backend/functions run seed:bannedTerms -- --project fart-map-dev` (same `gcloud auth application-default login` as the seeds); prod later with `--confirm-prod`. The server works without the seed (it falls back to its bundled copy), but the app's as-you-type check (chunk 3) reads the seeded doc. To change the list later: edit the file and re-run the seed; no app release needed.

- [ ] **Backfill the dev stats once (STORY-01-07-04).** The Rank tab's counters (`user_stats`) only count farts and reactions written after the story's dev deploy, so older dev accounts show too-low numbers. Once, after that deploy and while nobody is logging: `npm --prefix backend/functions run backfill:stats -- --project fart-map-dev` (same `gcloud auth application-default login` as the seeds). It recomputes every account from its farts and reactions, so re-running it later is also a repair. Prod needs nothing (no users yet).

- [x] **Backfill public stats and follow gates on dev once (other-profiles chunk 2).** Done 2026-12-18 (4 public stats, 7 follow gates). Someone's profile shows their public numbers from `public_stats` and decides the Follow button from `follow_gates`; both are only written for activity after the chunk's dev deploy, so older dev accounts show zeros and no Follow button. Once, after that deploy: `npm --prefix backend/functions run backfill:publicProfile -- --project fart-map-dev` (same `gcloud auth application-default login` as the seeds). Safe to re-run. Prod needs nothing (no users yet).

- [ ] **Review reports (STORY-01-05-03, ongoing once testers or users exist).** Reports are readable only in the Firebase console (Admin path), never in the app (DataContracts §3.12, §5.6). Nobody else looks at them.
  1. Firebase console → Firestore → `moderation_reports`, filter `status == OPEN`. Check at least weekly, and daily once the app is public.
  2. Do `reason_code == MINOR_SAFETY` first. Child-safety reports may need legal or authority escalation (`ContentSafety.md` §5).
  3. Open the target `farts/{target_id}`. A fart with 3 reports already has `is_hidden: true` (gone from the public map).
     - **Breaks the rules:** set `is_removed: true`, `removed_reason: "MODERATION"` on the fart (this also purges its precise location), then set the reports to `ACTIONED`.
     - **Fine:** set the reports to `DISMISSED`. If the fart was hidden, set `is_hidden: false` **and** `report_count: 0`, or the next single report hides it again.
  4. Set `updated_at` on each report you change.
  5. **"Ask us to look" emails** carry a fart reference: open `farts/{reference}` directly and decide as in step 3. Its reports are the ones whose `target_id` is that reference. Never tell the author who reported it.

- [ ] **Delete accounts asked for by email (settings-safety chunk 6, ongoing once the pages are online).** The web page promises 30 days. Never delete the user in the Firebase console: their farts and exact locations would stay.
  1. **Always check that the request is real: a sender address is easy to fake.** Write a new email (don't press Reply) to the Google address of the account, with a random code in it, and ask them to answer with that code. Delete only after an answer that quotes the code; an auto-reply doesn't count. The display name proves nothing, because everyone can see it. A guest account can't be found this way; those are deleted in the app.
  2. Switch to an up-to-date `main` and run `npm --prefix backend/functions ci`, so the script knows everything that has to go. Once per computer: `gcloud auth application-default login`, then `gcloud auth application-default set-quota-project <project id>`.
  3. Use PowerShell or Windows Terminal, not Git Bash. Look first: `npm --prefix backend/functions run account:delete -- --project <project id>`. It asks for the address (hidden while you type), then shows the name and counts. Nothing is changed.
  4. If they match the email, run it again with `--delete` at the end and type the name it shows. This can't be undone. Prod also needs `--confirm-prod`.
  5. If it breaks off, run it again; repeating it is safe. Then answer the email. A store subscription isn't cancelled by this, so remind them to cancel it in the store.

- [x] **Cloud Scheduler on dev, before merging the explore-map official-markers PR.** Done 2026-12-12: API was already on; Cloud Scheduler Admin granted to `firebase-adminsdk-fbsvc@fart-map-dev` (the deploy account). `pruneRegionCounts` is the first scheduled function, and the dev deploy fails without it.
  1. Google Cloud console → project `fart-map-dev` → APIs & Services → enable "Cloud Scheduler API";
  2. IAM → the deploy service account (the one in the `FIREBASE_SERVICE_ACCOUNT` secret) → add the role **Cloud Scheduler Admin**.
  3. Done 2026-12-12 (0 cells: no public farts on dev from the last 7 days). After that PR's dev deploy, once and while nobody is logging: `npm --prefix backend/functions run backfill:regionCounts -- --project fart-map-dev`. Farts logged before the deploy were never counted, so without it hiding or removing one would drive its day negative. Safe to re-run as a repair. Prod needs nothing (no users yet).

- [ ] **Official markers for the launch city (explore-map decision 12).** Pick the city and 15–30 landmarks, and write one joke each.
  1. Copy `backend/functions/official/markers.example.json` to a new `markers.json` in the same folder and fill it in: `slug` (lowercase, dashes), `lat`, `lng` (the exact spot; official markers aren't fuzzed), `text` (≤ 500 characters), `flavor` 1–5.
  2. Dev: `npm --prefix backend/functions run seed:official -- --project fart-map-dev --file official/markers.json` (same `gcloud auth application-default login` as the other seeds). Re-running updates text and position and keeps reactions.
  3. Retire one: `... seed:official -- --project fart-map-dev --remove <slug>`. Reports on official markers never auto-hide them, so check them in the weekly report review.
  4. Prod comes in `launch-readiness`: the same command with `--project fart-map-1a558 --confirm-prod`.

- [ ] **Play Data Safety: precise location (log-fart chunk 3).** The app now asks for Android precise (fine) location on the log sheet. Play Console → App content → Data safety → Location: tick **Precise location** as well as Approximate (collected, not shared, used for app functionality, optional). Do it before the next Play release.

- [ ] **Only if reaction pushes don't arrive on dev (STORY-01-08-03).** Google Cloud console → project `fart-map-dev` → APIs & Services → enable "Firebase Cloud Messaging API" (V1), if the `onReactionCreated` logs show `reaction_push_undelivered` or `push_send_failed` with a permission-type error code. It is normally on already.

## B. On the Mac: iOS has only been checked by CI

Windows can't build iOS, so nobody has run the iOS app by hand since the shell. CI proves it compiles, not that it works.

- [ ] Put the dev plist (and the prod one, once C is done) in `~/.fartmap/` and run `bash scripts/inject-config.sh`.
- [ ] Run `FartMap Dev` on a simulator. Check:
  - the shell and the age gate;
  - Google sign-in;
  - Profile → Link Google (a guest keeps the same uid).
- [ ] Commit the `Package.resolved` change Xcode makes (GoogleSignIn + FirebaseFunctions pins). It pins the exact iOS dependency versions, like a Gradle lockfile. Commit it in a small PR.
- [ ] Optional: register the **Mac's Android debug SHA-1/SHA-256** on the dev Android app (Firebase → Project settings → Your apps), so Google sign-in also works in Android builds made on the Mac. Then download the dev configs again (see "How the pieces fit").
- [ ] Decide the minimum iOS version (STATE "Pending owner decisions"; the template uses 18.2). It decides which devices can install the app.

## C. Prod parity: before the first prod release

The prod Firebase project exists but has only the basics. Repeat what dev has.

- [x] **Backend deploy setup on `prod`** (same as dev, `backend/README.md`). Done 2026-12-20 by an agent with `gcloud`:
  - Blaze plan (was already on);
  - created the `(default)` Firestore database in europe-west1, with delete protection. Before this, prod only had a database named `fart-map-prod`, and the app and `firebase.json` use `(default)`;
  - enabled the APIs dev has, plus App Check, Play Integrity, Secret Manager and API Keys;
  - deploy service account `firebase-adminsdk-fbsvc@fart-map-1a558`: added Cloud Scheduler Admin and Service Usage Consumer, so its roles now match dev's;
  - created the service agents and granted their roles: Eventarc, Pub/Sub, Scheduler, Functions, Artifact Registry and Cloud Build;
  - removed three grants on prod that pointed at **dev's** service accounts (`492158149673-…`: Eventarc receiver, Run invoker, Pub/Sub token creator). The prod compute account has these roles now.

  Expect one retry for Eventarc permission propagation on the first deploy.
- [ ] **Delete the empty `fart-map-prod` Firestore database** on prod. It has no collections and nothing uses it: `gcloud firestore databases delete --database=fart-map-prod --project fart-map-1a558`. Dev has a similar unused `fart-map-dev` database next to its `(default)`; check it is empty before deleting it too.
- [ ] **GitHub `prod` environment:**
  - [x] it exists, has its `FIREBASE_SERVICE_ACCOUNT` secret, and requires your approval for each run (reviewer added 2026-12-20);
  - [ ] once you're ready for a first prod backend, run Actions → Deploy backend → Run workflow → `prod` and approve it.
- [x] **Decide the reaction push throttle** (issue #62): decided 2026-12-13, batched per fart (`fart-detail` journey decision 4); built in its chunk 2.
- [ ] **Authentication on `prod`:** Anonymous is on. Enable **Google**: Firebase console → `fart-map-1a558` → Authentication → Sign-in method → Google → Enable, then pick the support email. It can't be done from the CLI: the console creates the OAuth web client it needs.
- [ ] **Android release signing.** The build and the `Release Android` workflow are ready (`.github/workflows/release-android.yml`); they need the upload key.
  1. Create an upload keystore once: Android Studio → Build → Generate Signed App Bundle → Create new. Save it **outside the repo** (for example `~/.fartmap/upload.jks`), and keep it and its passwords backed up, for example in a password manager. If you lose it, Play can reset the upload key, but that takes days.
  2. Local signed builds (optional): fill the `RELEASE_*` lines in `androidApp/secrets.properties` (see the template).
  3. GitHub → Settings → Environments → **prod** → add the secrets (Git Bash):
     ```bash
     base64 -w 0 ~/.fartmap/upload.jks | gh secret set RELEASE_KEYSTORE_BASE64 --env prod
     gh secret set RELEASE_STORE_PASSWORD --env prod
     gh secret set RELEASE_KEY_ALIAS --env prod
     gh secret set RELEASE_KEY_PASSWORD --env prod
     gh secret set MAPS_API_KEY_PROD --env prod      # the prod Maps key, item below
     ```
     The `gh secret set NAME` lines prompt for the value, so it never lands in your shell history.
  4. Register the upload key's SHA-1 and SHA-256 on the prod Android app (Firebase → `fart-map-1a558` → Project settings → Fart Map Android). Print them with `keytool -list -v -keystore ~/.fartmap/upload.jks` (keytool is in Android Studio's `jbr/bin`).
  5. Once the app exists in Play Console with Play App Signing, also register the **App signing key** SHAs from Play Console → Test and release → App integrity. Store installs are signed with Google's key, not yours, so Google sign-in fails without them.
  6. Build: Actions → Release Android → Run workflow (version name, track `none`) → approve. The signed `.aab` and `mapping.txt` are in the run's artifacts. **The first upload to Play must be done by hand** in Play Console (it creates the app's package); later runs can upload by themselves (next item).
- [ ] **Play uploads from CI (after the first manual upload):** Google Cloud console → `fart-map-1a558` → IAM → Service accounts → create `play-publisher` → Keys → add a JSON key. Play Console → Users and permissions → invite its email with *Release to testing tracks* on Fart Map. Then `gh secret set PLAY_SERVICE_ACCOUNT_JSON --env prod < key.json` and delete the local file. After that, picking track `internal` in the workflow uploads the bundle as a draft release. RevenueCat needs a Play service account too (`owner-store-setup`); it can be the same one if it also has the financial-data permissions.
- [ ] **iOS prod app:** make sure `com.ahmetbozkan.fartmap` is registered in the prod Firebase project.
- [ ] **Download the prod configs again** after the steps above, update `~/.fartmap/` and the `GOOGLE_SERVICES_JSON_PROD` / `GOOGLE_SERVICE_INFO_PLIST_PROD` secrets. CI has older prod files today, enough to compile but without the Google client.
- [ ] **Seed the prod catalog, after STORY-01-06-03 (purchases) merges.** Earlier, users would see locked items nobody can unlock. Then: `gcloud auth application-default login` with an account that can write prod Firestore, and `npm --prefix backend/functions run seed:catalog -- --project fart-map-1a558 --confirm-prod`. Without `--confirm-prod` the script refuses prod.
- [ ] **Maps key for prod:** created 2026-12-20 ("Maps Android (prod)" in `fart-map-1a558` → APIs & Services → Credentials). It only works with the Maps SDK for Android API, but it has **no app restriction yet**, because that needs the release SHA-1s.
  1. put it in `androidApp/secrets.properties` as `MAPS_API_KEY_PROD=`. To get the value: `gcloud services api-keys get-key-string projects/724491219824/locations/global/keys/fe59fca0-8fab-4d88-a154-0f413f2c3a74`;
  2. once the upload key and Play App Signing SHAs exist (item above), restrict it to Android apps: package `com.ahmetbozkan.fartmap` + those SHA-1s. Do this before the first public release.

## D. Map epic (EPIC-01-03)

- [x] **Google Maps API key (Android only; iOS uses MapKit, no key):** done for dev (owner, 2026-11-25). The prod key is item C.
  1. Google Cloud console for `dev` → enable "Maps SDK for Android";
  2. create an API key and restrict it to *Android apps*: package `com.ahmetbozkan.fartmap.dev` + your debug SHA-1(s), API = Maps SDK for Android. A restricted key is useless to anyone who pulls it out of the APK.
  3. put it in `androidApp/secrets.properties` as `MAPS_API_KEY_DEV=` (template next to it; never committed).

  Without it the map code still builds; tiles are blank.
- [x] **Dev test farts for the map (STORY-01-03-01).** Needed before the EPIC-01-03 test plan: there's no Log Fart flow yet (EPIC-01-04), so without these the map has no markers.
  1. Seed the catalog first (section A), because the farts use the starter avatars and sounds;
  2. `gcloud auth application-default login` (once), then `npm --prefix backend/functions run seed:farts -- --project fart-map-dev`;
  3. optional: `--center <lat>,<lng>` (default Istanbul) and `--count <n>` (default 30, max 200). Re-running replaces the same `seed_fart_*` docs, so nothing piles up.

  These are PUBLIC farts by a fake author, `seed_author_dev`, around the center. Only `fart-map-dev` and emulator projects are accepted, never prod.

## E. Paid Apple Developer account (99 USD/year): unlocks a group of iOS items

A free account can run the app on a simulator and on your own phone for 7 days. These need the paid account:

- [ ] **Sign in with Apple (Phase 2).** App Store guideline 4.8: an app that offers Google sign-in must also offer Apple's or a similar privacy-focused login. Not needed to build, but it **blocks the iOS store release** (or ship iOS without Google sign-in). Steps:
  - enable the capability on both bundle ids;
  - create a Services ID and a Sign in with Apple key;
  - enter them in Firebase Auth → Apple on dev and prod.
- [ ] **App Check (STORY-01-02-05, deferred, release-blocking per ADR-0015).** App Check proves requests come from your real app, not a script reusing your API keys.
  - **App Attest** (iOS): enable the capability, register in Firebase App Check;
  - **Play Integrity** (Android): needs the app in Play Console, then register it in App Check;
  - **debug tokens:** dev builds print one; add it under App Check → Manage debug tokens.

  Tell the autopilot when done so it picks up -05.
- [ ] **Push (EPIC-01-08, unblocks STORY-01-08-05):** an APNs auth key (.p8) uploaded to Firebase Cloud Messaging, for dev and prod. Android push works without it; iOS can't receive pushes until it exists.
- [ ] **App Store Connect app record + TestFlight** for testers.

## F. Monetization and launch (EPIC-01-06, EPIC-01-10)

> **Play, RevenueCat and AdMob: follow [the setup guide](../docs/breakdown/epics/04-owner-store-setup/setup-guide.md) step by step.** The items below say why each thing is needed; where they differ, the guide is newer.

- [ ] **Replace the placeholder fart sounds (STORY-01-05-04 and -06-01, before launch).** All 12 sounds (3 free, 9 paid) are generated by a script (`scripts/generate-sounds.mjs`): they work, but they sound synthetic. Produced clips sell the paid sounds better.
  Done through the `assets-sounds` epic: generate each sound with an AI sound-effect generator from the template and briefs in `planning/design/ArtBible.md` §5.5, check the tool's licence (§2), log it in `art/LICENCES.md`, and drop the takes in `art/inbox/`. Claude normalizes, names and places them.
- [ ] **Review the launch catalog before creating any store product (STORY-01-06-01).** `backend/catalog/launch-catalog.json` holds the 17 paid items and 3 packs (the starter pack `pack_starter` joined on 2026-12-24): ids, names, descriptions and pack contents were written by the autopilot. Names and descriptions can change any time; **ids can't** once a store product uses them (Play and App Store never allow renaming or reusing a product id). Edit the file (or ask an agent) before the step below.
- [ ] **Google Play developer account, start now: it is the longest lead time.** A *personal* account created after Nov 2023 must run a closed test with **at least 12 testers opted in for 14 days in a row** before it may apply for production ([Play help](https://support.google.com/googleplay/android-developer/answer/14151465)). An *organization* account skips that, but it needs a D-U-N-S number (can take up to 30 days). Line up the 12 testers early. A payments profile is also needed before in-app products can be sold.
- [ ] **Google Play app setup** (25 USD once): app record, internal testing track, Play App Signing (see C), store products for the catalog: one **non-consumable** (Play: one-time "in-app product") per item and pack, product id = the `item_id` / `pack_id` in `launch-catalog.json` (`store_product_id_android`). The free items get no product.
- [ ] **Launch prices (`store` epic decision 5, US base):** item $0.99, pack $2.99, starter pack $1.99, all-access $1.99 a month and $14.99 a year, no free trial.
  - Starter pack: a one-time product with the id `pack_starter`, like the other packs.
  - All-access on Play: **one** subscription with the id `all_access` and two auto-renewing base plans, `monthly` (every month) and `annual` (every year). Not two subscriptions: then someone could pay for both.
  - All-access on the App Store (needs E): one subscription group with two products, `all_access_monthly` (1 month) and `all_access_annual` (1 year).
  - In RevenueCat, attach both plans to the entitlement `all_access` and add both to the Offering `default`. The app sells only monthly and yearly periods, and hides any other.
- [ ] **Terms and Privacy pages, needed before all-access can be sold.** New accounts accept the Terms, so no live app can be built until both have a public address (`:shared:checkLegalPages`). Both stores also expect these links on a subscription, so the prod app hides every all-access offer until both have a public `https://` address. The dev app shows the offer with the links marked "(missing)".
  - Drafts of both, plus the account-deletion page, are in `backend/hosting/public/`. Have Terms and Privacy checked by someone qualified; `backend/hosting/README.md` lists what to ask about.
  - Tell Claude what goes into the marked gaps: publisher name as in the store listings, postal address if needed, governing law, how long support emails and Analytics data are kept, and the start date. A deploy stops while a gap is left.
  - Then deploy them yourself, from `backend/`: `firebase deploy --only hosting -P prod`.
- [ ] **Public support email address (`settings-safety` decision 3).** Create one for the app, not your personal address, and tell Claude. It is used for contact, data requests, appeals and deletion requests, and appears in the app (`SupportContact.Published` in `shared/.../core/platform/ContactHandoff.kt`; the live app hides "Contact us" until then) and on the web pages.
- [ ] **When the web pages are online:** check the addresses with Claude (`https://fart-map-1a558.web.app/terms`, `/privacy`, `/delete-account`). Enter the privacy and deletion addresses in Play Console, and the privacy address in App Store Connect. They go into `LegalLinks.Published` (`shared/.../core/platform/AllAccessOffer.kt`), one place for Android and iOS.
- [ ] **Enroll in the 15% fee programs before the first sale:** Apple's [Small Business Program](https://developer.apple.com/app-store/small-business-program/) (needs E) and Google Play's [reduced service fee](https://support.google.com/googleplay/android-developer/answer/10632485) (needs an account group).
- [ ] **App Store Connect** products for the catalog (needs E): non-consumables with the same ids (`store_product_id_ios`).
- [ ] **Dev Play app for test purchases (`monetization-plumbing` decision 7).** A second Play Console app, "Fart Map Dev", package `com.ahmetbozkan.fartmap.dev`. Internal testing only, never published. It gets the same product ids as prod, so test purchases from the dev build reach only `fart-map-dev`. Products can only be created after the app has a build that contains the billing library. **Builds from `main` have it once `monetization-plumbing` chunk 4 is merged:** upload a signed `devRelease` bundle by hand to the internal track, then create the products. Add your Gmail under Play Console → Settings → License testing, so test purchases are free.
- [ ] **RevenueCat:** one project with **two Android apps** (`com.ahmetbozkan.fartmap` and `.dev`; App Store later), each with its Play service-account key.
  - One entitlement for the subscription with the identifier **`all_access`** (the webhook looks for exactly this id), attached to both the monthly and the annual plan, and Offerings.
  - Project settings → **Transfer behavior: "Transfer to new App User ID"**, the default (decision 8: restoring moves purchases to the restoring account).
  - Webhook, dev (after `monetization-plumbing` chunk 2 is deployed to dev):
    - Integrations → Webhooks → add, filtered to the `.dev` app.
    - URL: `https://europe-west1-fart-map-dev.cloudfunctions.net/revenueCatWebhook`.
    - Authorization header value: print it with `gcloud secrets versions access latest --secret=REVENUECAT_WEBHOOK_AUTH --project fart-map-dev` and paste it as is (it starts with `Bearer `).
    - Then create a **secret API key (v1)** under API keys and store it: `gcloud secrets versions add REVENUECAT_API_KEY --project fart-map-dev --data-file=-` (paste the key, then Ctrl+D). It replaces the placeholder. Then run Actions → Deploy backend → `dev`: a new secret works only after a deploy.
  - Webhook, prod: the same with `fart-map-1a558`, once the webhook is added to `PROD_FUNCTIONS` at the store launch.
  - Every product to sell goes into the Offering `default` as a package, one product per package: the app only sells what the offering holds.
  - Public Android SDK keys (`goog_…`, one per app; safe inside the app, unlike the secret `sk_` key): put the **dev** one as `REVENUECAT_SDK_KEY_DEV` in the untracked secrets file of `androidApp` (same place as the Maps keys), **after** the secret key above is stored: the app registers every user at RevenueCat, and deleting an account must be able to delete them there. Keep the **prod** one (`REVENUECAT_SDK_KEY_PROD`) aside until an agent has put `revenueCatWebhook` and `onAccountDeletionRevenueCat` into prod (chunk 7). Without a key the store in the app reports itself unavailable. If the RevenueCat plugin is installed, an agent can create the entitlement, products and offerings.
- [x] **Secret Manager on dev** (done 2026-12-21): API on, `REVENUECAT_WEBHOOK_AUTH` (random) and `REVENUECAT_API_KEY` (placeholder) created, the deploy account has the Secret Manager Admin role. Until the real key is stored (see RevenueCat above) the webhook answers 500 `rc_no_api_key`. Prod needs the same before the webhook reaches prod; its Secret Manager API is already on.
- [ ] **AdMob:** an Android app (iOS later) and one rewarded ad unit. Until then the app uses Google's test ad units. Hand the app id and ad-unit id to an agent.
  - The agent adds the ad unit to `REWARDED_AD_UNITS` in `backend/functions/src/index.ts`, and both ids to `androidApp/build.gradle.kts`. Until then the callback grants nothing, and prod builds show no ads.
  - AdMob → **Privacy & messaging** → create and publish the **European regulations (GDPR)** message for the app. Without it the consent form can't appear, and people in the EEA and UK get no ads.
  - AdMob → Settings → **Test devices**: add your phone before you try the real ad unit. Tapping through real ads yourself can get the account suspended.
  - Play Console → App content: declare that the app **contains ads** and uses the **advertising ID** (for advertising; users known to be 18+ only), and add ads to the Data safety form.
  - Then, on the ad unit: Server-side verification → callback URL `https://europe-west1-fart-map-dev.cloudfunctions.net/admobRewardCallback` (dev), and press **Verify URL**. Prod gets its own ad unit with the `fart-map-1a558` URL at the store launch.
  - Before real users: exclude the `admobRewardCallback` request logs in Cloud Logging. Google sends the user id in the URL, and Cloud Run logs every URL by itself (an agent can do it).
- [ ] **Remote Config template** in dev and prod. For the ad cap, the **server** template needs `rewarded_ad_daily_cap` = 3; without it the function uses 3 anyway.
- [ ] **Which Claude terms apply to you? Needed before launch.** The consumer terms for the EEA and Switzerland say no commercial use, and that could matter for the app's code as well as its art (`design/AssetApproach.md`, Risks).
  1. Check your plan in Claude: Settings → Billing. Pro and Max are personal plans; Team, Enterprise and API are business plans.
  2. Open <https://www.anthropic.com/legal/consumer-terms> from your own country and look for "commercial".
  3. Tell an agent the plan, and what the page says. If it forbids commercial use, ask Anthropic or a lawyer before launch.
- [ ] **Legal question: can the mascot and avatars be protected?** Ask a lawyer whether AI-drawn art that you sell gets copyright in your country, and whether to register the name and mascot as a trademark.
- [ ] **Font files:** Inter and JetBrains Mono (OFL) for `core/design`, or tell an agent to download them.
- [ ] **App Store app id for share links.** The share text links to the App Store (`share-fart`, ADR-0035), which needs the numeric app id from the App Store Connect app record (App Information → Apple ID). Give it to an agent once the record exists; until then the share text carries only the Google Play link.
- [ ] **Domain + landing page** for App Links / Universal Links (EPIC-01-10, ADR-0023/0024; share links deferred to post-launch by ADR-0035).
  - Why else: Google Play's Data safety form asks for a **web URL where people can request account deletion** (`product/Growth.md` §2). In-app deletion exists; the page is now part of `settings-safety` chunk 3 on Firebase Hosting, so it no longer waits for the domain.
