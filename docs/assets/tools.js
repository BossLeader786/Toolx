import { saveResult, startResultCleanup } from "./result-store.js";

(() => {
  const docIcon = '<path d="M5 2h9l5 5v15H5zM14 2v6h5M8 12h8m-8 4h8"/>';
  const imageIcon =
    '<rect x="3" y="3" width="18" height="18" rx="2"/><circle cx="8" cy="8" r="1.5"/><path d="m3 18 6-6 4 4 3-3 5 5"/>';
  const icon = (paths) =>
    `<svg viewBox="0 0 24 24" aria-hidden="true">${paths}</svg>`;
  const drawer = document.getElementById("toolDrawer");
  const shade = document.getElementById("toolShade");
  const menuButton = document.getElementById("toolMenuButton");
  const main = document.getElementById("main");
  const closeButton = document.getElementById("closeTools");
  const workspace = document.getElementById("toolWorkspace");
  const controls = document.getElementById("toolControls");
  const guide = document.querySelector(".tool-guide");
  const legacyRoutes = new Map(
    [...drawer.querySelectorAll("a[data-tool]")].map((link) => [
      "#" + link.pathname.replace(/^\/|\/$/g, ""),
      link.pathname,
    ]),
  );

  function menu(open) {
    drawer.classList.toggle("open", open);
    drawer.inert = !open;
    main.inert = open;
    shade.hidden = !open;
    menuButton.setAttribute("aria-expanded", String(open));
    (open ? closeButton : menuButton).focus();
  }
  menuButton.onclick = () => menu(true);
  shade.onclick = closeButton.onclick = () => menu(false);
  document.addEventListener("keydown", (event) => {
    if (event.key === "Escape" && !shade.hidden) menu(false);
  });
  function render(n) {
    const image = workspace.dataset.group === "Image" || n === "Images to PDF";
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
    controls.innerHTML =
      '<div class="drop">' +
      icon(image ? imageIcon : docIcon) +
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
      btn = controls.querySelector(".process"),
      hint = controls.querySelector(".hint");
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
      workspace.hidden = guide.hidden = true;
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
        const { processFiles } = await import("./engine.js?v=3");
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
        workspace.hidden = guide.hidden = false;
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
  function redirectLegacy() {
    const route = legacyRoutes.get(location.hash);
    if (route) location.replace(route);
  }
  startResultCleanup();
  window.addEventListener("hashchange", redirectLegacy);
  redirectLegacy();
  if (workspace && !controls.querySelector("a")) {
    window.addEventListener("pageshow", (event) => {
      if (event.persisted) {
        workspace.parentElement.querySelector(".tx-stage")?.remove();
        workspace.hidden = guide.hidden = false;
        render(workspace.dataset.tool);
      }
    });
    render(workspace.dataset.tool);
  }
})();
