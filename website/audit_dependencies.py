"""Verify deployed npm assets and query advisory databases for exact versions."""
import argparse
import base64
import hashlib
import io
import json
import re
import tarfile
from pathlib import Path
from urllib.parse import urlencode
from urllib.request import Request, urlopen

# Source revision pinned in Mozilla PDF.js v6.5.438.
OPENJPEG_REVISION = "8314119b067c0fc77834731168daaebd379fdb12"

ROOT = Path(__file__).resolve().parents[1] / "docs" / "assets" / "vendor"
# The pdf-lib release lock contains two pako versions and pins tslib at 1.11.1.
# https://github.com/Hopding/pdf-lib/blob/v1.17.1/yarn.lock
BUNDLED_NPM = [
    ("@pdf-lib/standard-fonts", "1.0.0"),
    ("@pdf-lib/upng", "1.0.1"),
    ("pako", "1.0.10"),
    ("pako", "1.0.11"),
    ("tslib", "1.11.1"),
    # PDF.js compatibility build, pinned in the v6.5.438 package-lock.json.
    ("core-js", "3.51.0"),
]


def fetch(url, data=None):
    headers = {"User-Agent": "Toolx-website-dependency-audit"}
    if data is not None:
        headers["Content-Type"] = "application/json"
        data = json.dumps(data).encode()
    with urlopen(Request(url, data=data, headers=headers), timeout=25) as response:
        return response.read()


def verify_archives(archive_dir):
    sources = (ROOT / "SOURCES.txt").read_text()
    releases = re.findall(r"^([\w-]+)@([\d.]+)\n\s+npm archive integrity:\n\s+sha512-([^\s]+)",
                          sources, re.M)
    if {name for name, _, _ in releases} != {"pdf-lib", "pdfjs-dist"}:
        raise SystemExit("The vendor source inventory is incomplete.")
    versions = []
    for name, version, integrity in releases:
        package = f"{name}-{version}"
        filename = package + ".tgz"
        data = ((archive_dir / filename).read_bytes() if archive_dir else
                fetch(f"https://registry.npmjs.org/{name}/-/{filename}"))
        actual = base64.b64encode(hashlib.sha512(data).digest()).decode()
        if actual != integrity:
            raise SystemExit(f"Upstream integrity mismatch for {package}")
        root = ROOT / (package if name == "pdf-lib" else f"pdfjs-{version}")
        with tarfile.open(fileobj=io.BytesIO(data), mode="r:gz") as archive:
            files = ({"LICENSE.md": "LICENSE.md", "pdf-lib.min.mjs": "dist/pdf-lib.esm.min.js"}
                     if name == "pdf-lib" else {
                         "LICENSE": "LICENSE",
                         "pdf.min.mjs": "legacy/build/pdf.min.mjs",
                         "pdf.worker.min.mjs": "legacy/build/pdf.worker.min.mjs",
                         "pdf.renderer.min.mjs": "legacy/build/pdf.renderer.min.mjs",
                         **{member.name.removeprefix("package/"): member.name.removeprefix("package/")
                            for member in archive.getmembers() if member.isfile()
                            and member.name.startswith(("package/cmaps/", "package/standard_fonts/",
                                                        "package/iccs/", "package/wasm/"))
                            and "quickjs" not in member.name.lower()},
                     })
            actual_files = {path.relative_to(root).as_posix() for path in root.rglob("*") if path.is_file()}
            if actual_files != files.keys():
                raise SystemExit(f"Unexpected or missing vendored files in {root.name}")
            for local, upstream in files.items():
                if (root / local).read_bytes() != archive.extractfile("package/" + upstream).read():
                    raise SystemExit(f"Vendor file differs from pinned archive: {root.name}/{local}")
        print(f"{name}@{version}: verified {len(files)} files against npm release archive", flush=True)
        versions.append((name, version))
    return versions


def audit(packages):
    osv = json.loads(fetch("https://api.osv.dev/v1/querybatch", {"queries": [
        {"package": {"ecosystem": "npm", "name": name}, "version": version}
        for name, version in packages
    ]}))["results"]
    if len(osv) != len(packages):
        raise SystemExit("OSV response omitted packages.")
    github = json.loads(fetch("https://api.github.com/advisories?" + urlencode({
        "ecosystem": "npm", "affects": ",".join(f"{name}@{version}" for name, version in packages),
        "per_page": 100,
    })))
    affected = False
    for (name, version), result in zip(packages, osv, strict=True):
        ids = [advisory["id"] for advisory in result.get("vulns", ())]
        print(f"{name}@{version}: OSV {', '.join(ids) if ids else 'no matches'}")
        affected |= bool(ids)
    print("GitHub Advisory Database:", ", ".join(advisory["ghsa_id"] for advisory in github) or "no matches")
    openjpeg = json.loads(fetch("https://api.osv.dev/v1/query", {"commit": OPENJPEG_REVISION}))
    decoder_ids = [advisory["id"] for advisory in openjpeg.get("vulns", ())]
    print(f"OpenJPEG {OPENJPEG_REVISION[:12]}: OSV {', '.join(decoder_ids) if decoder_ids else 'no matches'}")
    if affected or github or decoder_ids:
        raise SystemExit("Review version-matched advisories before updating the site.")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--archives", type=Path, help="Use downloaded npm archives for integrity verification.")
    args = parser.parse_args()
    audit(verify_archives(args.archives) + BUNDLED_NPM)


if __name__ == "__main__":
    main()
