# SE114 Deep Links and App Links, 15-minute edition

The 15 Vietnamese slides tell the story from a YouTube link to Android's
verified app association and the UIT Mobile schedule route. Slide 2 uses
an original diagram to explain the two destinations for the same URL.

Open the [compact PDF](https://github.com/trungdangtapcode/UIT-Mobile-kt/releases/download/se114-deep-links-2026/SE114-Deep-Links-15min.pdf)
or browse the [full seminar](../README.md), [knowledge notes](../KNOWLEDGE.md)
and [phone demo](../DEMO.md).

| Time | Slides | Presenter cue |
| --- | --- | --- |
| 00:00–03:05 | 1–4 | Start with the same YouTube URL on the web and in the app. Trace the history from web resource addressing to Android, then distinguish custom URI schemes from App Links. |
| 03:05–07:15 | 5–8 | Introduce an implicit VIEW Intent and the receiving Activity. Explain when association is verified, how certificate matching identifies the eligible app, and when a browser opens. |
| 07:15–10:20 | 9–11 | Read the manifest filter and the Digital Asset Links declaration together. Compare the package ID and certificate with the installed app. Read the exact domain state from the device. |
| 10:20–13:50 | 12–14 | Follow the widget's PendingIntent into Activity callbacks and the date router. Show the public HTTPS links for two dates on the actual phone. |
| 13:50–14:20 | 15 | Summarize the roles of Android resolution, the domain association, and the app's validated route. Use the remaining time for a transition or question. |

## Build from source

Run `make pdf` with Tectonic installed. The output is
`build/SE114-Deep-Links-15min.pdf`. For TeX Live, use
`latexmk -xelatex -outdir=build -halt-on-error main.tex`.

The deck consumes pre-highlighted TeX from [snippets](snippets/).
After changing one of the raw source excerpts, run `make highlight` with
uv installed or supply your own Pygments command via `PYGMENTIZE`.
See [assets and licenses](assets/ASSETS.md) for image and font provenance.
