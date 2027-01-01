# UIT identity, assets and design references

## Design direction

The interface uses UIT blue, document-like reading surfaces, aligned academic
records and IT-related icons. See the [phone scope](MOBILE.md) and [phone gallery](README.md)
for the current implementation and review targets.

The Android app uses the original study-ledger mark, a stack of study cards
drawn independently for Campus Study Ledger. It appears in the adaptive launcher,
the app header, the assistant surfaces, widgets, and generated timetable images.
A color wash supplies the masthead background. The app continues to use cut
corners, Material 3 controls, and the existing light and dark palettes.

The university emblem and photo remain archived for the course materials and
earlier design evidence. They are outside the Android resource directories.

| Historical asset | Source |
| --- | --- |
| [Campus photograph](archive/uit-identity/uit_campus.jpg) | [UIT admissions photograph](https://tuyensinh.uit.edu.vn/sites/default/files/uploads/images/201809/dai-hoc-uit-3.jpg) |
| [UIT vector emblem](archive/uit-identity/uit_emblem.xml) | Existing seminar sources checked against [UIT's logo guidance](https://vi.uit.edu.vn/vi/page/huong-dan-su-dung-logo-truong-dai-hoc-cong-nghe-thong-tin) and [published emblem](https://www.uit.edu.vn/images/small-logo.png) |
| [UIT raster reference](archive/uit-identity/uit_official_mark.png) | [UIT public website](https://www.uit.edu.vn/images/small-logo.png) |

University imagery and identity remain university assets. The app's source-code
license covers the project's own code and assets.

## Repository banner

The [README banner](uit-mobile-banner.webp) is an AI-generated illustration of
UIT's main building. OpenAI ImageGen used the [campus photograph](archive/uit-identity/uit_campus.jpg)
credited above as an architectural reference. The 2172 × 724 WebP is used only in
the README. All phone images in the README are existing Compose renders.

<details>
<summary>ImageGen prompt</summary>

Design a finished ultra-wide landscape 3:1 masthead banner for the GitHub README
of a native Android app called UIT Mobile. Use the attached photograph purely as
the architectural reference for the University of Information Technology in Ho Chi
Minh City. Create original, refined, hand-drawn editorial artwork, like a
contemporary Vietnamese university screenprint travel poster at blue hour.
Preserve the unmistakable silhouette of the curved turquoise glass tower, its
white vertical core on the left and exterior spiral stairs on the far right, the
low campus wing, sidewalk and leafy tree line. Position this detailed building on
the right half with visible roof and base. Delicate ink linework, luminous blue
and teal window grid with a few warm amber lit windows, dramatic dark foliage
framing the bottom right, cyan-blue cloud silhouettes, pale apricot sunrise disc
behind the building. Midnight navy sky on the left flowing seamlessly into rich
UIT blue at right, a very subtle tactile silkscreen grain. Precise, minimal,
strongly graphic, architectural. Left-align one large single line of crisp, white,
bold Swiss grotesk type on the dark negative space in the left 45%, vertically
centered with generous margin: "UIT Mobile". Exactly that capitalization and
spelling. Add no subtitle and no other text anywhere, no badges, no icons, no
logos, no letters on the building, no devices, no interface mockups, no circuitry,
no neon, no flares, no ornamental framing, no watermark, no borders or margin.
Full bleed, premium, calm, clean, readable even at a small mobile width. Make the
whole composition as wide as possible, ideally 3:1.

</details>

## Typography

IBM Plex Sans Regular/Medium/SemiBold and IBM Plex Mono Regular are bundled from
[IBM's official Plex repository](https://github.com/IBM/plex). Plex Sans carries
academic content and controls. Plex Mono is reserved for section codes, period
labels, sync timestamps and numerical readouts.

The fonts use the SIL Open Font License; the unmodified license is included at
[licenses/IBM-Plex-OFL.txt](licenses/IBM-Plex-OFL.txt). No font download or third-party
image request is required at runtime. Font and UIT asset notices are also bundled
inside the APK under `assets/licenses/`.

Asset SHA-256 values are recorded in [asset-checksums.json](asset-checksums.json).

## Historical reference and template evaluation

| Reference | Applied guidance |
| --- | --- |
| [UIT identity](https://vi.uit.edu.vn/vi/page/huong-dan-su-dung-logo-truong-dai-hoc-cong-nghe-thong-tin) | Authentic lotus/orbit emblem, blue institutional identity and proper proportions. |
| [Carbon 2x Grid](https://carbondesignsystem.com/guidelines/2x-grid/overview/) | Technical hierarchy, consistent spacing units and predictable data alignment. |
| [Flowbite admin dashboard](https://github.com/themesberg/flowbite-admin-dashboard) | Compact navigation, practical control groups and usable data density. |
| [shadcn dashboard example](https://ui.shadcn.com/examples/dashboard) | Clear separation of navigation, filters, data and actions. |

These references were evaluated during the earlier revision, outside the current
phone-only product direction; the current
composition is also informed by the [visual audit](AI-SLOP-AUDIT.md). The implementation uses the
existing Material 3 Compose primitives and native Android resource pipeline.

## Design skill

[interface-design](https://skills.sh/dammyjay93/interface-design/interface-design)
from [Dammyjay93/interface-design](https://github.com/Dammyjay93/interface-design)
was installed into the user's Codex skills directory and applied to this revision.
The source was checked through its published skill listing and GitHub repository.
Project-specific decisions are recorded in
[.interface-design/system.md](../../.interface-design/system.md).

The skill remains a local development aid and is not an application dependency.
