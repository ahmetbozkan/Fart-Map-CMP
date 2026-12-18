# ADR-0035: Share card links to the stores only at launch; landing page and App Links deferred

- Status: Proposed
- Date: 2026-12-19
- Affects: ADR-0023 decision 1 (SHARE-01-lite), `planning/product/Growth.md` §4–§5, `features/share.md`

## Context
ADR-0023 put SHARE-01-lite into Phase 1 as four parts: a rendered share card, App Links / Universal Links on an owned domain, a web landing page with store badges, and Play Install Referrer attribution. The breakdown interview (`docs/breakdown/INTERVIEW.md`) later put only the share card on the launch bar and listed the invite link and landing page as post-launch (`epics/17-share-fart/epic.md`). The two conflicted. Stories and TikTok carry an image, not a tappable link, so the landing page mainly helps chat recipients and attribution.

## Decision
Owner choice in the `share-fart` framing (2026-12-19):
1. At launch the share card is an image only. The share text carries a voice line plus the App Store and Google Play links. The card itself prints "on the App Store & Google Play" with no URL and no QR code.
2. The web landing page, App Links / Universal Links for shares, and Play Install Referrer attribution move to post-launch. `share_link_opened` waits for them.
3. The rest of ADR-0023 (cold start, notification timing, visibility default as amended by ADR-0029) is unchanged.

## Alternatives
- A one-page store redirect on an owned domain (Firebase Hosting): one short link and countable opens, but needs the domain bought first. Rejected for now by the owner.
- The full ADR-0023 scope (per-fart landing page plus App Links): adds a backend chunk and domain setup before launch.

## Consequences
- `share-fart` needs no backend chunk and no domain.
- No install attribution from shares at launch; the share funnel stops at `share_created`.
- The owned domain is still needed for Play's account-deletion URL (`planning/OwnerTodo.md`), so it can carry the landing page later.
- On acceptance: mark ADR-0023 decision 1 as amended by this ADR and update `Growth.md` §4–§5 and `features/share.md` to match.
- Revisit when the domain exists or when share volume makes attribution worth measuring.
