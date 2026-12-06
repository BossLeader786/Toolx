"""Run the website's file and memory stress cases in Chromium mobile emulation."""
import os
import random
import tempfile
import threading
import time
from functools import partial
from http.server import SimpleHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path

from PIL import Image
from playwright.sync_api import expect, sync_playwright
from pypdf import PdfReader, PdfWriter

try:
    import psutil
except ImportError:
    psutil = None

ROOT = Path(__file__).resolve().parents[2] / "docs"
MIB = 1024 * 1024


class QuietHandler(SimpleHTTPRequestHandler):
    def log_message(self, *args):
        pass


def fixtures(folder):
    randomizer = random.Random(431)
    with Image.frombytes("L", (6000, 4000), randomizer.randbytes(24_000_000)) as image:
        image.save(folder / "large.jpg", quality=90)
    with Image.new("RGB", (6000, 4100)) as image:
        image.save(folder / "too-many-pixels.png")
    with Image.frombytes("L", (1200, 800), randomizer.randbytes(960_000)) as source:
        source.convert("RGB").save(folder / "image-page.pdf", "PDF", quality=90)
    with (folder / "image-page.pdf").open("rb") as source:
        reader = PdfReader(source)
        writer = PdfWriter()
        for _ in range(40):
            writer.add_page(reader.pages[0])
        writer.write(folder / "40-images.pdf")
    writer = PdfWriter()
    for _ in range(200):
        writer.add_blank_page(200, 200)
    writer.write(folder / "200-pages.pdf")
    writer.add_blank_page(200, 200)
    writer.write(folder / "201-pages.pdf")
    with (folder / "oversize.pdf").open("wb") as file:
        file.write(b"%PDF-1.4\n")
        file.truncate(50 * MIB + 1)


def memory_sampler(browser, stop, samples):
    if psutil is None:
        return None
    browser_cdp = browser.new_browser_cdp_session()
    processes = browser_cdp.send("SystemInfo.getProcessInfo")["processInfo"]
    pid = next(process["id"] for process in processes if process["type"] == "browser")
    chrome = psutil.Process(pid)

    def sample():
        while not stop.is_set():
            total = 0
            for process in [chrome, *chrome.children(recursive=True)]:
                try:
                    total += process.memory_full_info().pss
                except (psutil.Error, AttributeError):
                    pass
            if total:
                samples.append(total)
            stop.wait(0.1)

    thread = threading.Thread(target=sample, daemon=True)
    thread.start()
    return thread


def process(page, base, route, source, selection=None):
    page.goto(base + route)
    page.locator("#localFile").set_input_files(str(source))
    if selection:
        page.locator("select").select_option(selection)
    start = time.monotonic()
    page.locator(".process").click()
    return start


def main():
    with tempfile.TemporaryDirectory() as tmp, sync_playwright() as playwright:
        folder = Path(tmp)
        fixtures(folder)
        handler = partial(QuietHandler, directory=str(ROOT))
        with ThreadingHTTPServer(("127.0.0.1", 0), handler) as server:
            threading.Thread(target=server.serve_forever, daemon=True).start()
            base = f"http://127.0.0.1:{server.server_port}"
            executable = os.environ.get("TOOLX_CHROME")
            browser = playwright.chromium.launch(**({"executable_path": executable} if executable else {}))
            context = browser.new_context(**playwright.devices["Pixel 7"], accept_downloads=True)
            page = context.new_page()
            page_cdp = context.new_cdp_session(page)
            page_cdp.send("Emulation.setCPUThrottlingRate", {"rate": 4})
            crashes = []
            page.on("crash", lambda _: crashes.append(page.url))
            page.goto(base + "/")
            samples = []
            stop = threading.Event()
            sampler = memory_sampler(browser, stop, samples)
            time.sleep(0.5)
            baseline = samples[-1] if samples else None
            try:
                for _ in range(3):
                    start = process(page, base, "/image-resize/", folder / "large.jpg", "25%")
                    page.wait_for_url("**/download/?id=*", timeout=55_000)
                    with page.expect_download() as download:
                        page.locator("a[download]").click()
                    with Image.open(download.value.path()) as output:
                        assert output.size == (1500, 1000)
                    print(f"PASS 24 MP resize: {time.monotonic() - start:.2f} s", flush=True)

                start = process(page, base, "/split-pdf/", folder / "200-pages.pdf")
                page.wait_for_url("**/download/?id=*", timeout=55_000)
                expect(page.locator("a[download]")).to_have_count(200)
                print(f"PASS 200-page split: {time.monotonic() - start:.2f} s", flush=True)
                start = process(page, base, "/pdf-to-images/", folder / "40-images.pdf")
                page.wait_for_url("**/download/?id=*", timeout=55_000)
                expect(page.locator("a[download]")).to_have_count(40)
                print(f"PASS 40-page rasterization: {time.monotonic() - start:.2f} s", flush=True)

                for route, path, error in [
                    ("/image-resize/", "too-many-pixels.png", "24 megapixels"),
                    ("/split-pdf/", "201-pages.pdf", "200 pages"),
                    ("/pdf-to-images/", "oversize.pdf", "50 MB per file"),
                ]:
                    process(page, base, route, folder / path)
                    expect(page.locator(".hint")).to_contain_text(error)
                    expect(page.locator(".process")).to_be_enabled()
                    print(f"PASS rejected {path} and restored controls", flush=True)
                page.goto(base + "/")
                time.sleep(1)
                assert not crashes, crashes
            finally:
                stop.set()
                if sampler:
                    sampler.join()
                if baseline and samples:
                    print(f"Chromium process-tree PSS: baseline {baseline / MIB:.0f} MiB, "
                          f"peak {max(samples) / MIB:.0f} MiB, after navigation {samples[-1] / MIB:.0f} MiB")
                browser.close()
                server.shutdown()


if __name__ == "__main__":
    main()
