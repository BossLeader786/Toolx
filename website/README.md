# Toolx website

Edit the shared layout and page content under `templates/` and tool metadata in
`tools.json`. Run `python website/build.py` from the repository root and commit
the generated files under `docs/`. GitHub Pages serves the checked-in files.

- `python website/build.py --check` checks that the generated files are current.
- `python tests/website/smoke.py` checks metadata without JavaScript and verifies the browser tools.
- `python tests/website/stress.py` runs Chromium with the Pixel 7 viewport and
  4× page CPU throttling. Optional `psutil` measures total process-tree PSS on Linux.
- `python website/audit_dependencies.py` verifies vendored files against the pinned npm
  archives and checks exact deployed npm versions using OSV and GitHub advisories.
  PDF.js includes non-npm decoder code. The pinned build includes Mozilla's
  [OpenJPEG decoder refresh](https://github.com/mozilla/pdf.js/commit/f78635555020f8ffc271d911db89b8a5069d295e)
  and omits PDF scripting assets. The browser tests exercise local JPEG 2000 decoding.
