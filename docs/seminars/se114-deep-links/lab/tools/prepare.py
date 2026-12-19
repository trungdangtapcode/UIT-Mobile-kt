from pathlib import Path
import json
import re
import sys
import zipfile

APP_ID = "vn.edu.uit.se114.applinksdemo"
LABEL = re.compile(r"[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?")
MARKER = "<!-- OPTIONAL_HTTPS_FILTER -->"


def configure(host: str, directory: Path) -> None:
    manifest = Path("AndroidManifest.xml").read_text(encoding="utf-8")
    if manifest.count(MARKER) != 1:
        raise SystemExit("Manifest must have one optional App Links marker.")
    if host:
        labels = host.split(".")
        if (
            len(host) > 253
            or len(labels) < 2
            or not all(LABEL.fullmatch(label) for label in labels)
            or not labels[-1][0].isalpha()
        ):
            raise SystemExit("APP_LINK_HOST must be a lowercase DNS host, with no scheme, path or port.")
        app_link_filter = f"""<intent-filter android:autoVerify="true">
                <action android:name="android.intent.action.VIEW" />
                <category android:name="android.intent.category.DEFAULT" />
                <category android:name="android.intent.category.BROWSABLE" />
                <data android:scheme="http" />
                <data android:scheme="https" />
                <data android:host="{host}" android:path="/events/114" />
            </intent-filter>"""
        manifest = manifest.replace(MARKER, app_link_filter)
    (directory / "AndroidManifest.xml").write_text(manifest, encoding="utf-8")
    generated_package = directory / "generated" / APP_ID.replace(".", "/")
    generated_package.mkdir(parents=True, exist_ok=True)
    (generated_package / "DemoConfig.java").write_text(
        f"""package {APP_ID};

final class DemoConfig {{
    static final String APP_LINK_HOST = "{host}";

    private DemoConfig() {{}}
}}
""",
        encoding="utf-8",
    )


def add_dex(directory: Path) -> None:
    with zipfile.ZipFile(directory / "unsigned.apk", "a") as apk:
        apk.write(directory / "dex" / "classes.dex", "classes.dex", zipfile.ZIP_DEFLATED)


def add_evidence(host: str, directory: Path) -> None:
    manifest = (directory / "manifest.txt").read_text(encoding="utf-8")
    for expected in (APP_ID, "se114demo", "event", "launchMode"):
        if expected not in manifest:
            raise SystemExit(f"Packaged manifest does not contain {expected}.")
    if not host:
        if "android:autoVerify" in manifest:
            raise SystemExit("Default demo unexpectedly declares a verified App Link.")
        return
    for expected in (host, "/events/114", "android:autoVerify"):
        if expected not in manifest:
            raise SystemExit(f"Packaged App Links manifest does not contain {expected}.")

    signature = (directory / "apksigner.txt").read_text(encoding="utf-8")
    digest = re.search(r"Signer #1 certificate SHA-256 digest:\s*([0-9a-fA-F]{64})\b", signature)
    if not digest:
        raise SystemExit("Could not read the actual APK certificate digest.")
    fingerprint = ":".join(re.findall("..", digest.group(1).upper()))
    statement = [{
        "relation": ["delegate_permission/common.handle_all_urls"],
        "target": {
            "namespace": "android_app",
            "package_name": APP_ID,
            "sha256_cert_fingerprints": [fingerprint],
        },
    }]
    (directory / "assetlinks.json").write_text(
        json.dumps(statement, indent=2) + "\n", encoding="utf-8"
    )


if len(sys.argv) == 4 and sys.argv[1] in {"configure", "evidence"}:
    step = configure if sys.argv[1] == "configure" else add_evidence
    step(sys.argv[2], Path(sys.argv[3]))
elif len(sys.argv) == 3 and sys.argv[1] == "dex":
    add_dex(Path(sys.argv[2]))
else:
    raise SystemExit("Usage: prepare.py {configure|evidence} HOST WORK_DIR or prepare.py dex WORK_DIR")
