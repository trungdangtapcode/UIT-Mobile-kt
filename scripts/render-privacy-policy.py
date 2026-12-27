#!/usr/bin/env python3
"""Publish the same privacy text as the offline Android reader. No network access."""

import argparse
from html import escape
from pathlib import Path
import re
from string import Template
from textwrap import fill
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[1]
RES = ROOT / "feature/auth/src/main/res"
DOCUMENT = ROOT / "docs/PRIVACY-AND-TERMS.md"
SITE = ROOT / "build/play-site/uit-mobile/privacy"
TEMPLATE = Path(__file__).with_name("privacy-page.html")
HOST = "https://trungdangtapcode.github.io/uit-mobile/privacy/"
SLUGS = (
    "sign-in", "courses", "profile", "messages", "public-sources",
    "assistant", "ai", "security", "delete-data", "choices",
)


def read_policy(locale, defaults=None):
    directory = "values" if locale == "en" else "values-" + locale
    root = ET.parse(RES / directory / "privacy.xml").getroot()
    strings = {node.get("name").removeprefix("privacy_"): node.text for node in root.findall("string")}
    if defaults:
        expected = set(defaults) - {"email"}
        if strings.keys() != expected:
            raise ValueError(f"Unmatched translation keys in {directory}: {strings.keys() ^ expected}")
        strings["email"] = defaults["email"]
    if not re.fullmatch(r"[\w.+-]+@[\w.-]+\.[a-zA-Z]{2,}", strings["email"]):
        raise ValueError("Invalid privacy email")
    if strings["web_url"] != HOST + ("vi/" if locale == "vi" else ""):
        raise ValueError(f"Unexpected policy URL in {directory}")

    def array(name):
        elements = root.findall(f"./string-array[@name='privacy_{name}']/item")
        if len(elements) != len(SLUGS):
            raise ValueError(f"Unexpected {name} count in {directory}")
        return [
            strings[item.text.removeprefix("@string/privacy_")]
            if item.text.startswith("@string/privacy_") else item.text
            for item in elements
        ]

    headings = array("headings")
    if headings[SLUGS.index("delete-data")] != strings["section_controls"]:
        raise ValueError("The data removal shortcut must point to the right section")
    sections = [(slug, title, body.split(r"\n\n")) for slug, title, body in zip(SLUGS, headings, array("paragraphs"))]
    return strings, sections


def markdown(english, sections, vietnamese):
    def paragraph(text):
        return fill(text, width=82, break_long_words=False, break_on_hyphens=False)

    parts = [
        "# " + english["title"], english["version"],
        f'[English]({english["web_url"]}) · [Tiếng Việt]({vietnamese["web_url"]})',
        paragraph(english["summary"]), paragraph(english["overview"]),
    ]
    for _, heading, paragraphs in sections:
        parts.append("## " + heading)
        parts.extend(paragraph(p) for p in paragraphs)
    parts.extend([
        "## " + english["contact"], paragraph(english["contact_notice"]),
        f'[{english["email"]}](mailto:{english["email"]})',
        paragraph(english["correspondence"]),
        "## Terms of Use",
        "The [Terms of Use](TERMS-OF-USE.md) are a separate document.",
    ])
    return "\n\n".join(parts) + "\n"


def html(locale, strings, sections):
    chunks = []
    for slug, heading, paragraphs in sections:
        text = "\n".join(f"        <p>{escape(p)}</p>" for p in paragraphs)
        chunks.append(
            f'      <section aria-labelledby="{slug}">\n'
            f'        <h2 id="{slug}">{escape(heading)}</h2>\n'
            f'{text}\n      </section>'
        )
    return Template(TEMPLATE.read_text(encoding="utf-8")).substitute(
        {name: escape(value) for name, value in strings.items()},
        lang=locale, home=HOST, other_lang="vi" if locale == "en" else "en",
        other_url=HOST + ("vi/" if locale == "en" else ""),
        other_label="Tiếng Việt" if locale == "en" else "English",
        sections="\n".join(chunks),
    )


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--check", action="store_true", help="Check the published Markdown and translations without writing files.")
    args = parser.parse_args()
    english, en_sections = read_policy("en")
    vietnamese, vi_sections = read_policy("vi", english)
    if [len(p) for _, _, p in en_sections] != [len(p) for _, _, p in vi_sections]:
        raise ValueError("Translate all policy paragraphs before publication")
    files = {
        DOCUMENT: markdown(english, en_sections, vietnamese),
        SITE / "index.html": html("en", english, en_sections),
        SITE / "vi/index.html": html("vi", vietnamese, vi_sections),
    }
    if args.check:
        if DOCUMENT.read_text(encoding="utf-8") != files[DOCUMENT]:
            raise SystemExit("Privacy policy differs from the app. Run python3 scripts/render-privacy-policy.py.")
        print("Privacy policy translations and Markdown checked.")
        return
    for path, content in files.items():
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(content, encoding="utf-8")
        print(path.relative_to(ROOT))


if __name__ == "__main__":
    main()
