# SE114 Deep Links and App Links

An Android seminar on how a URL reaches an app and how the app chooses a screen.
The talk starts with a calendar link and traces it through web addressing, intent
resolution, website verification, and the UIT Mobile schedule screen.

- [Seminar knowledge notes](KNOWLEDGE.md) cover the history, Android mechanics, signing and validation, and a practical test matrix.
- [Phone demo](DEMO.md) contains tappable links for both dates, Windows commands, and recorded observations.
- [Presenter notes](REHEARSAL.md) map the 22 slides to a 20-minute talk.
- [Source credits](SOURCES.md) document references, asset attribution, and evidence provenance.
- [Compact Beamer deck](compact/README.md) covers the same topic in 15 slides.
- [Standalone Java lab](lab/README.md) exposes the receiving Activity callback and includes the route parser tests.

The [seminar release](https://github.com/trungdangtapcode/UIT-Mobile-kt/releases/tag/se114-deep-links-2026)
contains two Vietnamese slide PDFs, the seminar source archive, and the two signed
demo APKs. The [Preview manifest](https://github.com/trungdangtapcode/UIT-Mobile-kt/blob/e37c9e7/app/src/previewAppLinks/AndroidManifest.xml)
and [Kotlin URI parser](https://github.com/trungdangtapcode/UIT-Mobile-kt/blob/e37c9e7/app/src/main/kotlin/vn/edu/uit/mobile/widgets/PreviewScheduleAppLink.kt)
are part of the app source. The [public website source](https://github.com/trungdangtapcode/trungdangtapcode.github.io/tree/a0302f2fa65e219da039e881547844612835dca5)
contains the schedule fallback and the corresponding Digital Asset Links declaration.

## Build the PDF

The full Beamer deck has 22 slides.

Run `make pdf` in this directory. Tectonic writes `build/main.pdf`.
The same build exports the identical `build/SE114-Deep-Links.pdf` for sharing.
For a local TeX Live installation, use XeLaTeX:

```sh
mkdir -p build
latexmk -xelatex -outdir=build -halt-on-error main.tex
```

On Overleaf, upload the contents of this directory, choose XeLaTeX, and select
`main.tex`.
The included fonts and images are used directly from `assets/`. The project
also needs Beamer, PGF/TikZ, booktabs, tabularx, fancyvrb, and fontspec.

## Source map

| File | Purpose |
| --- | --- |
| `frames-01-07.tex` | Opening question, Web addresses, Intent resolution, and early App Indexing |
| `frames-08-13.tex` | Android verification history, signing identity, browser fallback, and Dynamic App Links |
| `frames-14-22.tex` | HTTPS setup, public YouTube statement, UIT Mobile widget implementation, and phone demonstration |
| `snippets/` | Illustrative HTTPS filter, production Kotlin excerpts, and the ADB command |
| `seminar-meta.tex` | Course, lecturer, and optional presenter names |
| `assets/` | Brand, fonts, photos, Android Settings, YouTube statement, and widget and calendar render provenance |

Slides 20–21 use Robolectric renders of the app UI with empty schedule data.
The ADB listing targets the separate preview package
`vn.edu.uit.mobile.preview`. See [Home screen widgets](https://github.com/trungdangtapcode/UIT-Mobile-kt/blob/e37c9e7/docs/HOME-WIDGETS.md)
for how the app handles calendar routes.

## Design references

The original theme draws on [Metropolis](https://ctan.org/pkg/beamertheme-metropolis)
for headings and the progress bar, and [Trigon](https://ctan.org/pkg/beamertheme-trigon)
for angular panels. It uses a UIT emblem, the UIT blue palette, and locally
bundled Be Vietnam Pro. The figures and diagrams record their sources in
`assets/`.
