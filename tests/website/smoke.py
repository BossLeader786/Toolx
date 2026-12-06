import io, threading, tempfile, os, subprocess, sys
from xml.etree import ElementTree
from pathlib import Path
from functools import partial
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer, SimpleHTTPRequestHandler
from playwright.sync_api import expect, sync_playwright
from PIL import Image
from pypdf import PdfReader, PdfWriter
from pypdf.generic import DecodedStreamObject, DictionaryObject, NameObject, NumberObject
repo=Path(__file__).resolve().parents[2]
root=repo/"docs"
subprocess.run([sys.executable, str(repo/"website"/"build.py"), "--check"], check=True)
server=ThreadingHTTPServer(("127.0.0.1",0),partial(SimpleHTTPRequestHandler,directory=str(root)))
threading.Thread(target=server.serve_forever,daemon=True).start()
base=f"http://127.0.0.1:{server.server_port}"
with tempfile.TemporaryDirectory() as tmp, sync_playwright() as p:
    tmp=Path(tmp)
    img=Image.new("RGB",(600,400),"orange")
    jpg=tmp/"sample.jpg"; png=tmp/"sample.png"; pdf=tmp/"sample.pdf"
    img.save(jpg); img.save(png); img.save(pdf,"PDF",resolution=72)
    # Large uncompressed image PDF for compression test.
    big=tmp/"large.pdf"
    Image.effect_noise((1800,1800),80).convert("RGB").save(big,"PDF",quality=100)
    jp2=io.BytesIO()
    Image.new("RGB", (80, 60), (220, 45, 35)).save(jp2, "JPEG2000")
    writer=PdfWriter()
    jp2_page=writer.add_blank_page(80, 60)
    embedded=DecodedStreamObject()
    embedded.set_data(jp2.getvalue())
    embedded.update({
        NameObject("/Type"): NameObject("/XObject"), NameObject("/Subtype"): NameObject("/Image"),
        NameObject("/Width"): NumberObject(80), NameObject("/Height"): NumberObject(60),
        NameObject("/BitsPerComponent"): NumberObject(8), NameObject("/ColorSpace"): NameObject("/DeviceRGB"),
        NameObject("/Filter"): NameObject("/JPXDecode"),
    })
    jp2_page[NameObject("/Resources")]=DictionaryObject({
        NameObject("/XObject"): DictionaryObject({NameObject("/Picture"): writer._add_object(embedded)})
    })
    drawing=DecodedStreamObject()
    drawing.set_data(b"q 80 0 0 60 0 0 cm /Picture Do Q")
    jp2_page[NameObject("/Contents")]=writer._add_object(drawing)
    jp2_pdf=tmp/"jpeg2000.pdf"
    writer.write(jp2_pdf)
    browser=getattr(p,os.environ.get('BROWSER','chromium')).launch()
    crawl=browser.new_page(java_script_enabled=False)
    sitemap=ElementTree.parse(root/"sitemap.xml")
    urls=[node.text for node in sitemap.findall(".//{http://www.sitemaps.org/schemas/sitemap/0.9}loc")]
    titles=set()
    assert len(urls)==len(set(urls))==12
    for url in urls:
        assert url.startswith("https://toolx.live/")
        route=url.removeprefix("https://toolx.live")
        assert crawl.goto(base+route).ok
        assert crawl.locator("h1").count()==1, route
        assert crawl.locator('link[rel="canonical"]').get_attribute("href")==url
        title=crawl.title()
        assert title and title not in titles, route
        titles.add(title)
        assert "noindex" not in crawl.locator('meta[name="robots"]').get_attribute("content")
        assert crawl.locator('meta[property="og:url"]').get_attribute("content")==url
        assert crawl.locator('meta[property="og:image"]').get_attribute("content")=="https://toolx.live/assets/social-card.png"
        if route == "/":
            expect(crawl.locator(".home-hero h1")).to_have_text("Free online PDF & image tools.")
            expect(crawl.locator(".home-hero p")).to_have_text("Everyday files, made simple.")
            for category, slugs in {
                "pdf": ["images-to-pdf", "pdf-compressor", "merge-pdf", "split-pdf", "pdf-to-images", "protect-pdf"],
                "image": ["jpg-to-png", "png-to-jpg", "image-resize"],
            }.items():
                section = crawl.locator(f".home-category-{category}")
                assert section.locator(".home-tool[href]").evaluate_all(
                    "(links) => links.map(link => link.getAttribute('href'))"
                ) == [f"/{slug}/" for slug in slugs]
            expect(crawl.locator(".home-tool svg")).to_have_count(10)
            unavailable = crawl.locator("div.home-tool")
            expect(unavailable.locator(".home-tool-label")).to_have_text("Background Remover")
            expect(unavailable.locator(".home-tool-status")).to_have_text("Coming soon")
            expect(crawl.locator(".toolx-home .home-privacy")).to_have_count(0)
            expect(crawl.locator('.site-footer a[href="/privacy/"]')).to_have_count(1)

            for width in (320, 390, 1440):
                crawl.set_viewport_size({"width": width, "height": 844})
                assert crawl.evaluate("document.documentElement.scrollWidth === innerWidth"), width
                for category, rows in (("pdf", 3), ("image", 2)):
                    cards = crawl.locator(f".home-category-{category} .home-tool").all()
                    bounds = [card.bounding_box() for card in cards]
                    assert len(bounds) == 2 * rows
                    assert len({box["x"] for box in bounds}) == 2, (width, category)
                    assert len({box["y"] for box in bounds}) == rows, (width, category)
                    assert len({(round(box["width"]), round(box["height"])) for box in bounds}) == 1

        if route not in ("/", "/privacy/"):
            expect(crawl.get_by_role("link", name="Back to home")).to_have_attribute("href", "/")
            expect(crawl.locator(".breadcrumb")).to_have_count(0)
            assert "BreadcrumbList" in crawl.locator('script[type="application/ld+json"]').text_content()
            assert crawl.locator(".tool-guide ol li").count()>=3
            assert crawl.locator(".tool-guide ul a").count()>=2
    for route in ("/download/", "/404.html"):
        crawl.goto(base+route)
        assert "noindex" in crawl.locator('meta[name="robots"]').get_attribute("content")
    assert crawl.request.get(base+"/assets/social-card.png").ok
    crawl.close()
    print("PASS sitemap, metadata and tool content without JavaScript",flush=True)

    if browser.browser_type.name == "chromium":
        footer_selector = '.footer-bottom a[href="/privacy/"]'
        hover_links = (footer_selector, ".home-tool-label", ".home-apk")
        mouse_page = browser.new_page()
        mouse_page.goto(base + "/")
        assert mouse_page.evaluate('matchMedia("(hover: hover) and (pointer: fine)").matches')
        for selector in hover_links:
            link = mouse_page.locator(selector).first
            link.hover()
            expect(link).to_have_css("text-decoration-line", "underline")
        mouse_page.mouse.move(0, 0)
        mouse_page.locator(".footer-bottom span").evaluate(
            "(label) => { label.tabIndex = -1; label.focus(); }"
        )
        mouse_page.keyboard.press("Tab")
        focused = mouse_page.locator(footer_selector)
        expect(focused).to_be_focused()
        expect(focused).to_have_css("outline-style", "solid")
        mouse_page.close()

        touch_page = browser.new_page(has_touch=True, viewport={"width": 390, "height": 844})
        touch_page.goto(base + "/")
        assert touch_page.evaluate('matchMedia("(hover: none) and (pointer: coarse)").matches')
        touch_page.evaluate("""() => {
            window.holdLink = (event) => event.preventDefault();
            document.addEventListener("click", window.holdLink);
        }""")
        for selector in hover_links:
            link = touch_page.locator(selector).first
            link.tap()
            expect(link).to_have_css("text-decoration-line", "none")
        touch_page.evaluate('document.removeEventListener("click", window.holdLink)')
        touch_page.locator(footer_selector).tap()
        expect(touch_page).to_have_url(base + "/privacy/")
        touch_page.goto(base + "/split-pdf/")
        expect(touch_page.locator(".tool-guide a").first).to_have_css("text-decoration-line", "underline")
        touch_page.get_by_role("link", name="Back to home").tap()
        expect(touch_page).to_have_url(base + "/")
        touch_page.close()
        print("PASS mouse hover, touch links, and keyboard focus", flush=True)

    # WebKit handles native attachment responses differently from fulfilled routes.
    apk_url="https://github.com/BossLeader786/Toolx/releases/latest/download/Toolx.apk"
    apk_bytes=b"APK download fixture"

    class ApkReleaseHandler(BaseHTTPRequestHandler):
        def do_GET(self):
            if self.path=="/latest/Toolx.apk":
                self.send_response(302)
                self.send_header("Location","/release/Toolx.apk")
                self.end_headers()
                return
            if self.path!="/release/Toolx.apk":
                self.send_error(404)
                return
            self.send_response(200)
            self.send_header("Content-Type","application/vnd.android.package-archive")
            self.send_header("Content-Disposition",'attachment; filename="Toolx.apk"')
            self.send_header("Content-Length",str(len(apk_bytes)))
            self.end_headers()
            self.wfile.write(apk_bytes)

    with ThreadingHTTPServer(("127.0.0.1",0),ApkReleaseHandler) as apk_server:
        threading.Thread(target=apk_server.serve_forever,daemon=True).start()
        apk_origin=f"http://127.0.0.1:{apk_server.server_port}"
        fake_apk=apk_origin+"/latest/Toolx.apk"

        routes=("/", "/protect-pdf/", "/unlock-pdf/")

        class ApkPageHandler(SimpleHTTPRequestHandler):
            def do_GET(self):
                if self.path not in routes:
                    super().do_GET()
                    return
                html=(root/self.path.lstrip("/")/"index.html").read_text()
                assert apk_url in html
                body=html.replace(apk_url,fake_apk).replace(
                    "frame-src ", "frame-src "+apk_origin+" "
                ).encode()
                self.send_response(200)
                self.send_header("Content-Type","text/html; charset=utf-8")
                self.send_header("Content-Length",str(len(body)))
                self.end_headers()
                self.wfile.write(body)

        handler=partial(ApkPageHandler,directory=str(root))
        with ThreadingHTTPServer(("127.0.0.1",0),handler) as apk_pages:
            threading.Thread(target=apk_pages.serve_forever,daemon=True).start()
            apk_context=browser.new_context(accept_downloads=True,viewport={"width":390,"height":844})
            apk_page=apk_context.new_page()
            apk_page.on("console",lambda message: print("APK BROWSER",message.type,message.text,flush=True))
            for route in routes:
                address=f"http://127.0.0.1:{apk_pages.server_port}"+route
                apk_page.goto(address)
                links=apk_page.locator('a[target="toolx-apk-download"]')
                assert links.count()==2, route
                for link in links.all():
                    assert link.get_attribute("href")==fake_apk
                    with apk_page.expect_download(timeout=10000) as event:
                        link.click()
                    result=event.value
                    assert result.suggested_filename=="Toolx.apk"
                    assert result.path().read_bytes()==apk_bytes
                    assert apk_page.url==address and len(apk_context.pages)==1, route
            apk_context.close()
            apk_pages.shutdown()
        apk_server.shutdown()
    print("PASS APK download keeps the original page and opens no tab",flush=True)

    for viewport in [{"width":390,"height":844},{"width":1440,"height":900}]:
        page=browser.new_page(viewport=viewport,accept_downloads=True)
        errors=[]
        offsite=[]
        violations=[]
        page.on("request", lambda request: offsite.append(request.url) if request.url.startswith(("http:", "https:")) and not request.url.startswith(base + "/") else None)
        page.on("pageerror",lambda e:errors.append(str(e)))
        page.on("console", lambda message: violations.append(message.text) if message.type == "error" and "Content Security Policy" in message.text else None)
        page.on("console",lambda m:print("BROWSER",m.type,m.text,flush=True))
        for slug in ["","images-to-pdf","merge-pdf","split-pdf","pdf-compressor","pdf-to-images","jpg-to-png","png-to-jpg","image-resize","protect-pdf","unlock-pdf","privacy"]:
            response=page.goto(base+"/"+(slug+"/" if slug else ""))
            assert response.status==200,slug
            if slug!="privacy":
                page.locator("#toolMenuButton").click()
                assert page.locator("#toolDrawer").is_visible()
                page.locator("#closeTools").click()
            assert page.locator("h1:visible").count()==1,slug
            assert page.evaluate("document.documentElement.scrollWidth <= innerWidth + 2"),slug
        cases=[("jpg-to-png",[jpg],".png"),("png-to-jpg",[png],".jpg"),("image-resize",[png],".png"),("images-to-pdf",[jpg,png],".pdf"),("merge-pdf",[pdf,pdf],".pdf"),("split-pdf",[pdf],".pdf"),("pdf-to-images",[pdf],".jpg"),("pdf-compressor",[big],".pdf")]
        for slug,files,ext in cases:
            page.goto(base+"/"+slug+"/")
            page.locator("#localFile").set_input_files([str(x) for x in files])
            if slug=="image-resize": page.locator("select").select_option("50%")
            expect(page.locator(".process")).to_be_enabled()
            page.locator(".process").click()
            try: page.wait_for_url("**/download/?id=*",timeout=60000)
            except Exception: raise AssertionError(slug+": "+str(page.evaluate("({url:location.href,hidden:document.querySelector(\'#toolWorkspace\')?.hidden, hint:document.querySelector(\'.hint\')?.textContent, loading:document.querySelector(\'.tx-stage\')?.textContent, files:document.querySelector(\'#localFile\')?.files.length, disabled:document.querySelector(\'.process\')?.disabled})"))+" errors="+str(errors))
            link=page.locator("#downloadStage a[download]").first
            with page.expect_download() as d: link.click()
            download=d.value
            assert download.suggested_filename.endswith(ext),slug
            dest=tmp/("output-"+slug+ext); download.save_as(dest)
            assert dest.stat().st_size>0
            if ext==".pdf":
                count=len(PdfReader(dest).pages)
                assert count==(2 if slug in ["images-to-pdf","merge-pdf"] else 1),slug
                if slug=="pdf-compressor": assert dest.stat().st_size<big.stat().st_size
            else:
                with Image.open(dest) as result:
                    result.verify()
                if slug=="image-resize":
                    assert Image.open(dest).size==(300,200)
            print("PASS",viewport["width"],slug,flush=True)
        page.goto(base+"/pdf-to-images/")
        page.locator("#localFile").set_input_files(str(jp2_pdf))
        page.locator(".process").click()
        page.wait_for_url("**/download/?id=*")
        with page.expect_download() as item:
            page.locator("a[download]").click()
        with Image.open(item.value.path()) as rendered:
            r,g,b=rendered.getpixel((80,60))
            assert r>190 and g<70 and b<70, (r,g,b)
        print("PASS local JPEG 2000 decoder",viewport["width"],flush=True)
        for slug,filename in [("jpg-to-png","bad.jpg"),("merge-pdf","bad.pdf"),("pdf-to-images","bad.pdf")]:
            page.goto(base+"/"+slug+"/")
            payload={"name":filename,"mimeType":"application/octet-stream","buffer":b"invalid file"}
            page.locator("#localFile").set_input_files([payload,payload] if slug=="merge-pdf" else payload)
            page.locator(".process").click()
            expect(page.locator(".hint")).to_contain_text("valid")
            assert page.locator(".process").is_enabled()
            print("PASS invalid input",slug,flush=True)
        assert not errors,errors
        assert not offsite,offsite
        assert not violations,violations
        page.close()
    # Two results can coexist in one profile, and expiry removes the old files
    # during a normal site visit without reopening either download link.
    context=browser.new_context()
    first=context.new_page()
    first.clock.install()
    second=context.new_page()
    for tab, source in [(first, jpg), (second, png)]:
        slug="jpg-to-png" if source == jpg else "png-to-jpg"
        tab.goto(base + "/" + slug + "/")
        tab.locator("#localFile").set_input_files(str(source))
        tab.locator(".process").click()
        tab.wait_for_url("**/download/?id=*")
        expect(tab.locator("a[download]")).to_be_visible()
    first.reload()
    expect(first.locator("a[download]")).to_have_attribute("download", "sample.png")
    expect(second.locator("a[download]")).to_have_attribute("download", "sample.jpg")
    first.clock.fast_forward(3_605_000)
    expect(first.locator("#downloadStage h1")).to_have_text("This download has expired")
    expect(first.locator("a[download]")).to_have_count(0)
    first.goto(base + "/")
    assert first.evaluate("""async () => {
        const { pruneExpiredResults } = await import('/assets/result-store.js');
        return (await pruneExpiredResults()) === Infinity;
    }""")
    print("PASS independent downloads and background expiry", flush=True)
    context.close()

    # A result created by the previous site remains downloadable after migration.
    legacy=browser.new_page()
    legacy.route(base + "/old-result-fixture", lambda route: route.fulfill(
        content_type="text/html", body="<title>Legacy result fixture</title>",
    ))
    legacy.goto(base + "/old-result-fixture")
    legacy_id=legacy.evaluate("""async () => {
        const id = crypto.randomUUID();
        const database = await new Promise((resolve, reject) => {
            const request = indexedDB.open("toolx-results", 1);
            request.onupgradeneeded = () => request.result.createObjectStore("results");
            request.onsuccess = () => resolve(request.result);
            request.onerror = () => reject(request.error);
        });
        await new Promise((resolve, reject) => {
            const tx = database.transaction("results", "readwrite");
            tx.oncomplete = resolve;
            tx.onabort = () => reject(tx.error);
            tx.objectStore("results").put({
                created: Date.now(),
                tool: "JPG to PNG",
                outputs: [{ name: "legacy.png", type: "image/png", bytes: new ArrayBuffer(8) }],
            }, id);
        });
        database.close();
        return id;
    }""")
    legacy.goto(base + "/download/?id=" + legacy_id)
    expect(legacy.locator("a[download]")).to_have_attribute("download", "legacy.png")
    legacy.close()
    print("PASS legacy IndexedDB migration", flush=True)

    # Hold a real worker open so the test can check both termination paths.
    page=browser.new_page()
    page.clock.install()
    page.add_init_script("""{
        window.stoppedWorkers = 0;
        const terminate = Worker.prototype.terminate;
        Worker.prototype.terminate = function () {
            window.stoppedWorkers++;
            return terminate.call(this);
        };
    }""")
    page.route("**/assets/processor-worker.js", lambda route: route.fulfill(
        content_type="application/javascript",
        body="self.onmessage = () => self.postMessage({ progress: 'Worker processing' });",
    ))
    page.goto(base + "/merge-pdf/")
    page.locator("#localFile").set_input_files([str(pdf), str(pdf)])
    page.locator(".process").click()
    expect(page.get_by_role("status")).to_have_text("Worker processing")
    page.get_by_role("button", name="Cancel", exact=True).click()
    expect(page.locator(".hint")).to_have_text("Processing cancelled.")
    assert page.evaluate("window.stoppedWorkers") == 1
    page.locator(".process").click()
    expect(page.get_by_role("status")).to_have_text("Worker processing")
    page.clock.fast_forward(45_001)
    expect(page.locator(".hint")).to_contain_text("Processing timed out.")
    assert page.evaluate("window.stoppedWorkers") == 2
    expect(page.locator(".process")).to_be_enabled()
    assert page.evaluate("""async () => {
        const { pruneExpiredResults } = await import('/assets/result-store.js');
        return (await pruneExpiredResults()) === Infinity;
    }""")
    page.unroute("**/assets/processor-worker.js")
    page.locator(".process").click()
    page.wait_for_url("**/download/?id=*")
    expect(page.locator("a[download]")).to_have_attribute("download", "merged.pdf")
    print("PASS cancellation, timeout, and retry", flush=True)
    browser.close()
