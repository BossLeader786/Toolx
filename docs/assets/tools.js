import { saveResult, startResultCleanup } from "./result-store.js";

(() => {
  const pdf = [
      "Images to PDF",
      "PDF Compressor",
      "Merge PDF",
      "Split PDF",
      "Protect PDF",
      "Unlock PDF",
      "PDF to Images",
    ],
    images = ["JPG to PNG", "PNG to JPG", "Image Resize"];
  const doc = '<path d="M5 2h9l5 5v15H5zM14 2v6h5M8 12h8m-8 4h8"/>',
    img =
      '<rect x="3" y="3" width="18" height="18" rx="2"/><circle cx="8" cy="8" r="1.5"/><path d="m3 18 6-6 4 4 3-3 5 5"/>';
  const icon = (p) => '<svg viewBox="0 0 24 24">' + p + "</svg>";
  const drawer = document.getElementById("toolDrawer"),
    shade = document.getElementById("toolShade"),
    hamb = document.getElementById("toolMenuButton"),
    workspace = document.getElementById("toolWorkspace");
  const home = [
    ...document.querySelectorAll("main > .hero,main > .bento,main > .privacy"),
  ];
  function menu(open) {
    drawer.classList.toggle("open", open);
    drawer.inert = !open;
    shade.hidden = !open;
    hamb.setAttribute("aria-expanded", String(open));
    if (open) drawer.querySelector("button").focus();
    else hamb.focus();
  }
  hamb.onclick = () => menu(true);
  shade.onclick = () => menu(false);
  document.addEventListener("keydown", (e) => {
    if (e.key === "Escape" && !shade.hidden) menu(false);
  });
  const item = (n, p) =>
    '<a class="item" style="color:inherit" href="' +
    (n === "Home" ? "/" : "/" + n.toLowerCase().replaceAll(" ", "-") + "/") +
    '">' +
    icon(p) +
    n +
    '<span style="margin-left:auto;color:#81736e">›</span></a>';
  drawer.innerHTML =
    '<div style="display:flex;justify-content:space-between;align-items:center;margin-bottom:24px"><b style="font-size:21px">Explore tools</b><button aria-label="Close menu" id="closeTools"><svg viewBox="0 0 28 28" aria-hidden="true"><path d="M6 6L22 22M22 6L6 22" fill="none" stroke="#171715" stroke-width="2.4" stroke-linecap="round"/></svg></button></div>' +
    item("Home", '<path d="m3 10 9-7 9 7v11h-7v-7h-4v7H3z"/>') +
    '<div class="section">PDF Tools</div>' +
    pdf.map((n) => item(n, doc)).join("") +
    '<div class="section">Image Tools</div>' +
    images.map((n) => item(n, img)).join("");
  drawer.onclick = (event) => {
    if (event.target.closest("#closeTools")) menu(false);
  };
  const slug = (n) => n.toLowerCase().replaceAll(" ", "-");
  function render(n) {
    home.forEach((x) => (x.hidden = n !== "Home"));
    workspace.hidden = n === "Home";
    if (n === "Home") return;
    if (n === "Protect PDF" || n === "Unlock PDF") {
      workspace.innerHTML =
        "<h1>" +
        n +
        "</h1><p>" +
        (n === "Protect PDF"
          ? "Protect your PDF with a password."
          : "Remove password protection using your existing password.") +
        '</p><div class="drop" style="border:0"><svg viewBox="0 0 24 24" aria-hidden="true"><rect x="5" y="10" width="14" height="11" rx="2"/><path d="' +
        (n === "Protect PDF"
          ? "M8 10V6a4 4 0 0 1 8 0v4"
          : "M8 10V6a4 4 0 0 1 8 0") +
        'M12 14v3"/></svg><h2 style="margin-top:16px">Available in the Android app</h2><p>Download Toolx to use this tool. Your files are processed locally on your device.</p><a class="cta" href="https://github.com/BossLeader786/Toolx/releases/latest/download/Toolx.apk">Download for Android ↓</a></div>';
      return;
    }
    const image = images.includes(n) || n === "Images to PDF";
    const select = (label, values) =>
      '<label class="option">' +
      label +
      "<select>" +
      values.map((v) => "<option>" + v + "</option>").join("") +
      "</select></label>";
    const opts =
      n === "Images to PDF"
        ? select("Page size", ["Original", "A4", "A3", "Letter"]) +
          select("Orientation", ["Auto", "Portrait", "Landscape"])
        : n === "PDF Compressor"
          ? select("Compression", ["Medium", "Low", "High"])
          : n === "Image Resize"
            ? select("Scale", ["100%", "75%", "50%", "25%"])
            : n === "Split PDF"
              ? select("Split mode", ["All pages", "Page range"]) +
                '<label class="option">Page range<input id="pageRange" placeholder="2-5" style="width:100px"></label>'
              : "";
    const desc = {
      "Images to PDF": "Convert your images into a single PDF document.",
      "PDF Compressor":
        "Reduce PDF size by converting pages to images. Text selection, links and forms will be lost.",
      "Protect PDF": "Secure your PDF with a password.",
      "Unlock PDF": "Remove password protection using your existing password.",
      "JPG to PNG": "Convert JPG images to PNG format.",
      "PNG to JPG": "Convert PNG images to JPG format.",
      "Merge PDF": "Combine multiple PDF files into one.",
      "Split PDF": "Extract pages from your PDF.",
      "PDF to Images": "Convert PDF pages into images.",
      "Image Resize": "Change your image dimensions.",
    };
    workspace.innerHTML =
      "<h1>" +
      n +
      "</h1><p>" +
      desc[n] +
      '</p><div class="drop">' +
      icon(image ? img : doc) +
      '<h2 style="font-size:19px;margin-top:14px">Select ' +
      (image ? "images" : "PDF files") +
      '</h2><p id="chosenFile">Choose from your device</p><button class="cta" id="chooseFile">Choose files</button><input id="localFile" type="file" ' +
      (image
        ? n === "JPG to PNG"
          ? 'accept="image/jpeg,.jpg,.jpeg"'
          : n === "PNG to JPG"
            ? 'accept="image/png,.png"'
            : 'accept="image/jpeg,image/png,image/webp"'
        : 'accept=".pdf,application/pdf"') +
      " " +
      (["Images to PDF", "Merge PDF"].includes(n) ? "multiple" : "") +
      " hidden></div>" +
      (opts ? '<div class="options">' + opts + "</div>" : "") +
      '<button class="process" disabled>' +
      ({
        "Images to PDF": "Create PDF",
        "PDF Compressor": "Compress PDF",
        "Protect PDF": "Protect PDF",
        "Unlock PDF": "Unlock PDF",
      }[n] || "Process files") +
      ' <span style="float:right">→</span></button><p class="hint" role="alert" hidden></p>';
    document.getElementById("chooseFile").onclick = () =>
      document.getElementById("localFile").click();
    const input = document.getElementById("localFile"),
      btn = workspace.querySelector(".process"),
      hint = workspace.querySelector(".hint");
    let busy = false;
    input.onchange = () => {
      document.getElementById("chosenFile").textContent =
        Array.from(input.files)
          .map((f) => f.name)
          .join(", ") || "Choose from your device";
      btn.disabled = input.files.length < (n === "Merge PDF" ? 2 : 1);
      hint.textContent = "";
      hint.hidden = true;
    };
    btn.onclick = async () => {
      if (busy) return;
      busy = true;
      btn.disabled = true;
      input.disabled = true;
      const choose = document.getElementById("chooseFile");
      choose.disabled = true;
      const files = Array.from(input.files);
      const options = Array.from(
        workspace.querySelectorAll("select"),
        (element) => element.value,
      );
      if (n === "Split PDF")
        options.push(document.getElementById("pageRange").value);
      const loading = document.createElement("section");
      loading.className = "tx-stage";
      loading.innerHTML =
        '<div class="tx-wave" aria-hidden="true"><i></i><i></i><i></i></div><p role="status">Processing files…</p><button type="button" class="cta">Cancel</button>';
      const message = loading.querySelector("p");
      const cancel = loading.querySelector("button");
      const controller = new AbortController();
      cancel.onclick = () =>
        controller.abort(new Error("Processing cancelled."));
      workspace.after(loading);
      workspace.hidden = true;
      window.scrollTo(0, 0);
      cancel.focus();
      const onPageHide = () =>
        controller.abort(new Error("Processing cancelled."));
      window.addEventListener("pagehide", onPageHide, { once: true });
      const timeout = setTimeout(() => {
        controller.abort(
          new Error("Processing timed out. Try a smaller file or fewer pages."),
        );
      }, 45_000);
      try {
        const { processFiles } = await import("./engine.js?v=2");
        const outputs = await processFiles(
          n,
          files,
          options,
          controller.signal,
          (value) => {
            message.textContent = value;
          },
        );
        controller.signal.throwIfAborted();
        clearTimeout(timeout);
        cancel.hidden = true;
        message.textContent = "Preparing downloads…";
        const id = await saveResult({
          tool: n,
          outputs,
          original: files.reduce((bytes, file) => bytes + file.size, 0),
          pages: n === "Images to PDF" ? files.length : null,
        });
        location.assign("/download/?id=" + encodeURIComponent(id));
      } catch (error) {
        loading.remove();
        workspace.hidden = false;
        hint.textContent = controller.signal.aborted
          ? controller.signal.reason.message
          : error.name === "QuotaExceededError"
            ? "Browser storage is full. Try smaller files or clear Toolx site data and retry."
            : error.message ||
              "Browser storage or processing failed. Please retry.";
        hint.hidden = false;
        busy = false;
        input.disabled = false;
        choose.disabled = false;
        btn.disabled = input.files.length < (n === "Merge PDF" ? 2 : 1);
        btn.focus();
      } finally {
        clearTimeout(timeout);
        window.removeEventListener("pagehide", onPageHide);
      }
    };
  }
  function route() {
    const names = [...pdf, ...images];
    const legacy = names.find((n) => "#" + slug(n) === location.hash);
    if (legacy) {
      location.replace("/" + slug(legacy) + "/");
      return;
    }
    render(
      names.find(
        (n) => location.pathname.replace(/^\/|\/$/g, "") === slug(n),
      ) || "Home",
    );
  }
  startResultCleanup();
  if (workspace) {
    window.addEventListener("hashchange", route);
    // A restored history entry can capture the loading state just before navigation.
    window.addEventListener("pageshow", (event) => {
      if (event.persisted) {
        workspace.parentElement.querySelector(".tx-stage")?.remove();
        route();
      }
    });
    route();
  }
})();
