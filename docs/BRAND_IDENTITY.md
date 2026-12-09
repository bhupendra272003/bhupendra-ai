# VYRON AI Brand Identity

## Working brand architecture

- **Parent brand:** BCR Group
- **Product:** VYRON AI
- **Product descriptor:** Private, offline-first personal AI assistant
- **Product credit:** A BCR Group product

BCR is a family-inspired initialism:
- **B** — Bhupendra
- **C** — Chandan Singh Deora
- **R** — Rekha Kunwar

This is the selected working identity for the product interface. It is not a statement that a company has been legally incorporated, registered, or trademarked. Before public commercial release, verify the chosen company and product names, domains, and trademarks in the relevant jurisdictions.

## Visual direction

A calm, premium technology identity that feels personal, trustworthy, and enduring.

| Token | Hex | Use |
|---|---|---|
| Midnight | #0B1020 | Main app and splash background |
| Deep teal | #16364A | Supporting logo field |
| Warm gold | #D9B875 | BCR mark and emphasis |
| Soft ivory | #F1E4C4 | Primary mark lettering |
| Signal teal | #70D6B2 | Secondary mark accent and positive status |
| Muted blue | #8EA2C9 | Supporting interface copy |

## Logo usage

- The canonical source is the exact `bcr logo.png` asset in `bhupendra272003/bcr-vyron-ipl`. Keep its filename unchanged in that project.
- The IPL Unity asset `Assets/Resources/BCRGroupLogo.png` and the VYRON Android resource `android/app/src/main/res/drawable-nodpi/bcr_group_logo.png` are byte-identical copies of that approved source (same Git blob SHA). Use this same crest for the Android launcher, splash screen, chat header, About screen, and every VYRON AI surface; do not redraw, recolor, or substitute another logo.
- Do not create a separate VYRON monogram or alternate company crest. VYRON AI is the product name; BCR GROUP is the company identity.
- VYRON AI remains the dominant product name on the launch and home screens.
- Keep the full crest centered and legible at launcher-icon sizes; do not place additional taglines inside the icon.
- Android themed icons must use the same BCR crest artwork; do not substitute a VYRON-only glyph.
- Keep backgrounds dark and avoid glow-heavy or overly ornamental effects.

## Launch experience

1. Android system splash shows the VYRON/BCR mark on midnight.
2. Android transitions to the branded native home screen.
3. The home screen identifies VYRON AI and credits BCR Group.
4. The early-build status remains visible until model runtime and device validation are complete.

## Product truth and privacy

The brand must not imply that AI inference is available when no runtime/model is installed. The current Android build is a local UI and model-management foundation; no network permission or automatic cloud transfer is added by the branding work.
