"""Render the checked-in static site with the Python standard library."""
import argparse
import json
from html import escape
from pathlib import Path
from string import Template

SOURCE = Path(__file__).resolve().parent
DOCS = SOURCE.parent / "docs"
BASE = "https://toolx.live"
APK = "https://github.com/BossLeader786/Toolx/releases/latest/download/Toolx.apk"
TOOLS = json.loads((SOURCE / "tools.json").read_text())
BY_SLUG = {tool["slug"]: tool for tool in TOOLS}


def template(name, **data):
    return Template((SOURCE / "templates" / f"{name}.html").read_text()).substitute(data)


def link(tool, drawer=False):
    attrs = ' class="item" data-tool' if drawer else ""
    return f'<a{attrs} href="/{tool["slug"]}/">{escape(tool["name"])}</a>'


def breadcrumbs(route, name):
    return {
        "@type": "BreadcrumbList",
        "itemListElement": [
            {"@type": "ListItem", "position": i, "name": label, "item": BASE + url}
            for i, (label, url) in enumerate([("Home", "/"), (name, route)], 1)
        ],
    }


def head_tags(route, title, description, structured_data):
    if route is None:
        return ""
    canonical = BASE + route
    image = BASE + "/assets/social-card.png"
    image_alt = "Toolx. Free online PDF and image tools."
    tags = [f'<link rel="canonical" href="{canonical}">']
    for prop, value in {
        "type": "website", "site_name": "Toolx", "url": canonical,
        "title": title, "description": description, "image": image,
        "image:width": "1200", "image:height": "630", "image:alt": image_alt,
    }.items():
        tags.append(f'<meta property="og:{prop}" content="{escape(value, quote=True)}">')
    for name, value in {
        "card": "summary_large_image", "title": title, "description": description,
        "image": image, "image:alt": image_alt,
    }.items():
        tags.append(f'<meta name="twitter:{name}" content="{escape(value, quote=True)}">')
    schema = json.dumps({"@context": "https://schema.org", "@graph": structured_data},
                        ensure_ascii=False, separators=(",", ":")).replace("<", "\\u003c")
    tags.append(f'<script type="application/ld+json">{schema}</script>')
    return "\n  ".join(tags)


def page(title, description, content, *, route=None, schema=(), extra_script=""):
    groups = {group: [tool for tool in TOOLS if tool["group"] == group] for group in ("PDF", "Image")}
    return template(
        "layout", title=escape(title), description=escape(description), content=content,
        robots="index, follow, max-image-preview:large" if route else "noindex, follow",
        metadata=head_tags(route, title, description, schema), apk_url=APK, extra_script=extra_script,
        pdf_links="".join(link(tool) for tool in groups["PDF"]),
        image_links="".join(link(tool) for tool in groups["Image"]),
        drawer_pdf_links="".join(link(tool, drawer=True) for tool in groups["PDF"]),
        drawer_image_links="".join(link(tool, drawer=True) for tool in groups["Image"]),
    )


def tool_body(tool):
    name = escape(tool["name"])
    intro = escape(tool["description"])
    android = tool.get("android")
    controls = (
        f'<a class="cta" href="{APK}" target="toolx-apk-download">Download for Android ↓</a>' if android
        else '<noscript>Enable JavaScript to process files in your browser.</noscript>'
    )
    steps = "".join(f"<li>{escape(step)}</li>" for step in tool["steps"])
    related = "".join(f'<li>{link(BY_SLUG[slug])}</li>' for slug in tool["related"])
    return f'''<div id="toolWorkspace" data-tool="{name}" data-group="{tool["group"]}">
  <nav class="breadcrumb" aria-label="Breadcrumb"><a href="/">Home</a><span aria-hidden="true">›</span><span aria-current="page">{name}</span></nav>
  <h1>{name}</h1>
  <p class="tool-intro">{intro}</p>
  <div id="toolControls">{controls}</div>
</div>
<div class="tool-guide">
  <section aria-labelledby="steps"><h2 id="steps">{'How to use the Android tool' if android else 'How to use this tool'}</h2><ol>{steps}</ol></section>
  <section aria-labelledby="output"><h2 id="output">What to expect</h2><p>{escape(tool["details"])}</p></section>
  <section aria-labelledby="related"><h2 id="related">Related tools</h2><ul>{related}</ul></section>
</div>'''


def files():
    directory = "".join(f"<li>{link(tool)}</li>" for tool in TOOLS if not tool.get("android"))
    home = template("home", apk_url=APK, tool_directory=(
        f'<section class="tool-directory"><h2>Use a browser tool</h2><ul>{directory}</ul></section>'))
    yield "index.html", page(
        "Free Online PDF & Image Tools | Toolx",
        "Merge, split and compress PDFs. Convert JPG, PNG and WebP files or resize images directly in your browser.",
        home, route="/", schema=[{"@type": "WebSite", "@id": BASE + "/#website", "name": "Toolx",
                               "url": BASE + "/", "inLanguage": "en"}])
    for tool in TOOLS:
        route = f'/{tool["slug"]}/'
        yield route[1:] + "index.html", page(
            tool["title"] + " | Toolx", tool["description"], tool_body(tool),
            route=route, schema=[breadcrumbs(route, tool["name"])])
    yield "privacy/index.html", page(
        "Privacy Policy | Toolx", "Learn how Toolx processes your files locally, stores results in your browser and deletes expired downloads.",
        template("privacy"), route="/privacy/")
    yield "download/index.html", page(
        "Download Your Result | Toolx", "Download the file generated by your Toolx browser session.",
        '<section class="tx-stage" id="downloadStage" aria-live="polite"><p>Loading result…</p></section>',
        extra_script='<script type="module" src="/download/result.js?v=2"></script>')
    yield "404.html", page("Page Not Found | Toolx", "Find the PDF and image tools available on Toolx.", template("404"))
    urls = ["/", *(f'/{tool["slug"]}/' for tool in TOOLS), "/privacy/"]
    locations = "\n".join(f"  <url><loc>{BASE + route}</loc></url>" for route in urls)
    yield "sitemap.xml", ('<?xml version="1.0" encoding="UTF-8"?>\n'
                          '<urlset xmlns="http://www.sitemaps.org/schemas/sitemap/0.9">\n'
                          f'{locations}\n</urlset>\n')


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--check", action="store_true", help="Fail if a generated file is out of date.")
    args = parser.parse_args()
    stale = []
    for name, content in files():
        path = DOCS / name
        if args.check:
            if not path.is_file() or path.read_text() != content:
                stale.append(name)
        else:
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_text(content)
    if stale:
        raise SystemExit("Regenerate with python website/build.py: " + ", ".join(stale))


if __name__ == "__main__":
    main()
