# How Fart Map's images are made

Findings and decision for the mascot, the avatars, the app icon and the illustrations. Checked and decided on **2026-12-26**. The style itself is in `ArtBible.md`. Sounds are not covered.

> **Update, 2026-12-27:** Claude's vector art stays, but the owner rejected the mint mascot in costumes as generic. Avatars are now separate characters in a printed-comic style (`ArtBible.md` §1). The points below about one shared mascot, and the trial's "same character" test, no longer apply. The findings on tools, terms and risks still do.

## Decision (owner, 2026-12-26)
1. **Claude draws the images as vector art (SVG).** The mascot is built once, and every avatar reuses that same body and face.
2. **The owner gives feedback only.** Claude shows drafts, the owner says what to change and approves.
3. **Trial first:** the mascot sheet plus Cloud Nine, The Gas Monarch and Backdraft Dragon. The drawing starts from scratch; the quick test made during this investigation is not reused.
4. **If the trial fails,** the fallback is an AI image tool, with Ideogram Plus as the first candidate and the prompts in `art/prompts/avatars-1.md`. That is a new owner decision, because it costs money.

## Why vector fits
| | Claude vector | AI image tool |
|---|---|---|
| Same character every time | Same shapes reused, so it can't drift | Good with reference images, never guaranteed |
| Exact colors, transparency, safe circle | Exact | Has to be checked and repaired |
| Later drops | Reuse the same source files | The model may have changed or been shut down |
| Icon layers, one-color icon, dev variant | Taken from the same file | Extra work |
| Richness and charm | **Weaker:** can look geometric | Stronger |
| Owner effort | Feedback | About 4 images per item to generate and sort |
| Extra cost | None beyond the Claude plan | See below |

What we know: a throwaway test of two avatars kept one character, exact colors and a transparent background, and was recognizable at pin size. It also looked a bit geometric, one arm floated and the scepter hid the rim light. No hard costume was tried, which is why the dragon is in the trial.

A human illustrator was offered as an option and not chosen. No prices were researched.

## The trial
Make: the mascot sheet (four views, six expressions), then `avatar_free_cloud`, `avatar_gas_monarch` and `avatar_backdraft_dragon`.

**It passes when all of these are true:**
- [ ] The owner would pay for the Monarch and the Dragon, and likes Cloud Nine as a free avatar.
- [ ] All three are clearly the same character.
- [ ] Each one is recognizable at 40 dp in all five ring colors, on the dark map.
- [ ] Everything is inside the 80 % circle, and the art bible checklist (§7) passes.
- [ ] At most three feedback rounds per image were needed.

**It fails** when the owner still finds an image stiff or cheap after three rounds. Then we stop and decide on the fallback before drawing the other seven.

## AI tools compared (fallback)
All read on 2026-12-26. "Not confirmed" means no official page we could read said so.

| | Ideogram | OpenAI GPT Image | Recraft | Google Nano Banana | Midjourney | Adobe Firefly |
|---|---|---|---|---|---|---|
| **Same character** | 1–5 reference images; the docs name mascots | Several reference images | 1–10 *style* references; same character not confirmed | Up to 14 references, 4 for characters | Reference tools exist, V8 details unclear | Not confirmed |
| **Transparent PNG** | Yes, also with references (4.5 and 4.6); needs a paid plan or credits | Listed in the API guide, not per model; ChatGPT app not confirmed | Background removal in its tool server; direct output not confirmed | Yes, only on Nano Banana 3 through the API | Not confirmed | Not confirmed |
| **Flat cel-shaded quality** | Not tested | Not tested | Not tested; can also output SVG | Not tested | Not tested | Not tested |
| **Commercial use** | Yes, stated | API: business terms, not read. ChatGPT in the EU: a business addendum applies, but permission isn't stated clearly | Paid: yes. Free: no | No clear clause found | Not confirmed | Not confirmed |
| **Ownership** | Claims none, assigns you its rights | You own the output | Paid: you own it. Free: Recraft owns it | Google claims none | Not confirmed | Not confirmed |
| **Private** | On Plus and up. Not with credits only | Not confirmed | Paid: yes. Free: public | Paid API data isn't used to improve products | Stealth needs Pro or Mega | Not confirmed |
| **Price** | Plus: $20/month, $24 of credits | About $0.05 per 1024 px image (2.6, high) | Basic about $12/month (third-party figure) | About $0.03 per 1K image | Basic about $10/month (third-party figure) | From $9.99/month |
| **Owner effort** | Low: website | Medium: API key | Low: website | Medium: API key | Medium | Low: website |

Notes:
- **Google:** the Gemini API terms bar using it "as part of" an app likely to be accessed by under-18s. Fart Map allows 13+. Whether that covers art made beforehand is unclear, so we avoid the API.
- **Recraft:** you may not use the images to train AI models. Images made on Free stay Recraft's, even after upgrading.
- **Not allowed for any tool:** naming a real character, brand or artist in a prompt.

## Risks
**⚖ = needs a legal check before launch. This document is not legal advice.**

- ⚖ **Copyright on sold AI art.** The US Copyright Office says prompts alone don't make you the author. In March 2026 the Supreme Court declined to hear the Thaler case, so the human-author rule stands. Claude's SVGs are AI output too, so vector doesn't solve this. We can sell the avatars, but may not be able to stop someone copying them. Creative human edits and selection can be protected, and "feedback only" gives a weaker claim than editing the art. Other countries, including the owner's, were not checked. A trademark for the mascot and name is worth asking about.
- ⚖ **Claude's own terms.** The consumer terms for the EEA and Switzerland (effective 2025-10-08) assign outputs to the user but say no commercial or business use. The Commercial Terms (effective 2025-06-17) let the customer own outputs. The version for other countries was not read. The owner isn't sure which terms apply; this could matter for the code as well as the art. It's in `planning/OwnerTodo.md` §F.
- **App Store.** The guidelines (updated 2026-10-16) have no rule we found against finished AI art inside an app. 5.2.1 requires the rights to everything in the app. **4.3(b) names "fart" apps** as low-quality, so original, consistent art helps the review. Icons and screenshots must fit a 4+ rating (2.3.8).
- **Google Play.** The AI content policy is about apps that generate content for users, which ours doesn't. The page doesn't mention pre-made art. The Intellectual Property policy still applies.
- **EU AI Act, Article 50.** The labeling duty for people using AI covers deep fakes. An invented cartoon doesn't look like one, in our reading.
- **Style in later drops.** Low risk with vector: the shared mascot file is versioned in git. With an AI tool the risk is real, since models get shut down (gpt-image-1 went on 2026-10-23).

## Skills
No skill was found that makes one mascot in many costumes and exports transparent images.

| Skill | What it does | Use for us |
|---|---|---|
| `unslop` | Several skills share the name. The ones checked clean up AI-sounding text, or code | None for images |
| `taste-mascot` | One SVG character in 3–5 poses on a shared body | Right idea, but no costumes or PNG export. Its page says "Not reviewed yet" |
| `ai-image-generator` (jezweb) | Prompts and calls for the Gemini and OpenAI APIs | Only for the fallback; needs an API key and some model facts are out of date |
| `icon-set-generator`, `logo-designer-skill` | SVG icons and logos | Not for characters |
| Recraft tool server | Images, styles, background removal | Only for the fallback; needs a paid account |

**Recommendation:** install nothing. After the trial passes, write a small project skill with the shared body, the palette, the export steps and the pin check, so later drops are made the same way.

## Could not confirm
- Midjourney's terms and plan pages, and Adobe's Firefly help pages, refused to load.
- Whether the ChatGPT app gives real transparent PNGs and keeps images private: no official page found.
- Recraft's plan prices on its own page. The figure above is from third parties.
- OpenAI's business terms and Ideogram's API agreement and privacy policy were not read. Ideogram's terms are dated 2024-08-14.
- Google's image prices came from an automated summary of a long page. Check them before relying on them.
- No AI tool was tried, so nothing here proves its drawing quality.

## Sources (2026-12-26)
- Ideogram: [terms](https://ideogram.ai/legal/tos), [pricing](https://ideogram.ai/pricing), [reference images](https://docs.ideogram.ai/create/reference-images), [transparent backgrounds](https://docs.ideogram.ai/create/transparent-backgrounds)
- OpenAI: [EU terms](https://openai.com/policies/eu-terms-of-use/) (2026-01-16), [terms elsewhere](https://openai.com/policies/row-terms-of-use/) (2026-01-01), [image guide](https://developers.openai.com/api/docs/guides/image-generation), [API pricing](https://developers.openai.com/api/docs/pricing)
- Recraft: [terms](https://www.recraft.ai/terms) (2026-10-21), [developer terms](https://www.recraft.ai/legal/developer-terms) (2026-10-20), [pricing](https://www.recraft.ai/pricing), [ownership](https://www.recraft.ai/docs/trust-and-security/ownership.md), [API docs](https://www.recraft.ai/docs), [tool server](https://github.com/recraft-ai/mcp-recraft-server); plan price from [Hokai](https://hokai.io/hub/tools/recraft) (third party)
- Google: [Gemini API terms](https://aistudio.google.com/docs/terms) (2026-03-23), [image guide](https://aistudio.google.com/docs/image-generation), [pricing](https://aistudio.google.com/docs/pricing)
- Midjourney: [private creations](https://docs.midjourney.com/hc/en-us/articles/28014645615373-Keeping-Your-Creations-Private) and [Omni Reference](https://docs.midjourney.com/hc/en-us/articles/36285124473997), both from search excerpts only; price from a third-party search summary
- Adobe: [Firefly plans](https://www.adobe.com/products/firefly/plans.html), [AI guidelines](https://www.adobe.com/legal/licenses-terms/adobe-gen-ai-user-guidelines.html) (2026-05-15)
- Anthropic: [consumer terms](https://www.anthropic.com/legal/consumer-terms), [commercial terms](https://www.anthropic.com/legal/commercial-terms)
- Copyright: [US Copyright Office report, part 2](https://www.copyright.gov/ai/Copyright-and-Artificial-Intelligence-Part-2-Copyrightability-Report.pdf) (January 2025), [Supreme Court, Thaler](https://www.hklaw.com/en/insights/publications/2026/03/the-final-word-supreme-court-refuses-to-hear-case-on-ai-authorship) (law firm summary)
- Stores and law: [App Review Guidelines](https://developer.apple.com/app-store/review/guidelines/), [Play AI content policy](https://support.google.com/googleplay/android-developer/answer/14094294), [Play intellectual property](https://support.google.com/googleplay/android-developer/answer/9888072), [EU AI Act, Article 50](https://artificialintelligenceact.eu/article/50/)
- Skills: [taste-mascot](https://skills-hub.ai/skills/taste-skill-taste-mascot), [jezweb design assets](https://github.com/jezweb/claude-skills/tree/main/plugins/design-assets), [logo-designer-skill](https://github.com/neonwatty/logo-designer-skill), [unslop](https://github.com/cursor/plugins/tree/main/pstack/skills/unslop)
