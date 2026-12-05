import io, threading, tempfile, os
from pathlib import Path
from functools import partial
from http.server import ThreadingHTTPServer, SimpleHTTPRequestHandler
from playwright.sync_api import sync_playwright
from PIL import Image
from pypdf import PdfReader
root=Path(__file__).resolve().parents[2]/"docs"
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
    browser=getattr(p,os.environ.get('BROWSER','chromium')).launch()
    for viewport in [{"width":390,"height":844},{"width":1440,"height":900}]:
        page=browser.new_page(viewport=viewport,accept_downloads=True)
        errors=[]
        page.on("pageerror",lambda e:errors.append(str(e)))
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
            page.wait_for_function("!document.querySelector('.process').disabled")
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
        for slug,filename in [("jpg-to-png","bad.jpg"),("merge-pdf","bad.pdf"),("pdf-to-images","bad.pdf")]:
            page.goto(base+"/"+slug+"/")
            payload={"name":filename,"mimeType":"application/octet-stream","buffer":b"invalid file"}
            page.locator("#localFile").set_input_files([payload,payload] if slug=="merge-pdf" else payload)
            page.locator(".process").click()
            page.wait_for_function("document.querySelector('.hint').textContent.includes('valid')")
            assert page.locator(".process").is_enabled()
            print("PASS invalid input",slug,flush=True)
        assert not errors,errors
        page.close()
    browser.close()
