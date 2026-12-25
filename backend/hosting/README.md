# Public web pages

Terms, Privacy and account deletion (`settings-safety` decisions 6 and 7), plain HTML in `public/`. Once deployed to prod:

- `https://fart-map-1a558.web.app/terms`
- `https://fart-map-1a558.web.app/privacy`
- `https://fart-map-1a558.web.app/delete-account`

**These are drafts, written by an AI agent from what the code does. They are not legal advice.** Have Terms and Privacy checked by someone qualified before they go live.

## Placeholders
A deploy stops (`check-ready.mjs`) while any `[[NAME]]` is left in a page. Replace the whole `<mark>…</mark>`, not only the text inside.

| Name | What goes there |
|---|---|
| `SUPPORT_EMAIL` | The public support address (also inside the `mailto:` links) |
| `LEGAL_NAME` | The person or company that publishes the app, as in the store listings |
| `POSTAL_ADDRESS` | A postal address, if the reviewer says one is needed; otherwise remove it |
| `GOVERNING_LAW` | The country whose law applies |
| `EFFECTIVE_DATE` | The day the pages go live |
| `ANALYTICS_RETENTION` | As set in Google Analytics → Admin → Data retention |
| `EMAIL_RETENTION` | How long support emails are kept |
| `LEGAL_REVIEW` | A hidden comment in Terms and Privacy. Remove it after the review |

## Deleting an account by email request
The deletion page promises this within 30 days. The owner runs `account:delete` (steps in `planning/OwnerTodo.md`), which does the same as `deleteAccount` in the app. **Deleting the user in the Firebase console is not enough:** the profile, farts and exact locations would stay.

## Ask the reviewer about
- Terms: age and parental consent per country, liability, governing law, the content licence, the Apple section.
- Privacy: legal reasons, transfers outside the EU, the rights section for each launch country (an EU or UK representative may be needed).
- A deleted fart's story and approximate location stay on the server, hidden, until the account is deleted.
- Guest accounts can only be deleted in the app. Google Play expects a way that doesn't need the app.

## Keep them true
Change the pages in the same PR as a change to what is collected, who receives it or how long it is kept (`planning/architecture/DataContracts.md` §3.18, `Observability.md`). They already describe parts that ship before launch but aren't all live yet: the notification switches, the deletion page in Settings, the stored Terms acceptance (`first-run` chunk 4), and buying and ads on iOS.

## A new Terms version
When the Terms change in a way people must accept, raise the number in `terms.html` ("Version 1, in effect from …") and `CURRENT_TERMS_VERSION` in `AllAccessOffer.kt` together; a test fails if they differ. From `first-run` chunk 4 on, new accounts store the version they accepted. Nothing asks existing accounts to accept a new version yet.

## Preview and deploy
From `backend/`:

- Preview: `firebase emulators:start --only hosting -P dev`
- Check: `node hosting/check-ready.mjs`
- Deploy to prod, the owner only: `firebase deploy --only hosting -P prod`

CI never deploys hosting: `deploy-backend.yml` names its targets and this isn't one. After the first deploy, put the Terms and Privacy addresses into `LegalLinks.Published` (`shared/.../core/platform/AllAccessOffer.kt`).
