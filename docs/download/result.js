import { readResult, resultExpiresAt } from "../assets/result-store.js";

const titles = Object.freeze({
  "PDF Compressor": "PDF compressed!",
  "Images to PDF": "PDF created!",
  "Merge PDF": "PDFs merged!",
  "Split PDF": "PDF split!",
  "PDF to Images": "Images created!",
  "JPG to PNG": "Image converted!",
  "PNG to JPG": "Image converted!",
  "Image Resize": "Image resized!",
});
const stage = document.getElementById("downloadStage");
const id = new URLSearchParams(location.search).get("id");
const validId = /^[0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12}$/i;
const urls = [];
let expiryTimer;
let expiry = 0;

function add(tag, text, cssClass, parent = stage) {
  const element = document.createElement(tag);
  element.textContent = text;
  if (cssClass) element.className = cssClass;
  parent.append(element);
  return element;
}

function revokeDownloads() {
  for (const url of urls.splice(0)) URL.revokeObjectURL(url);
}

function showUnavailable(message) {
  clearTimeout(expiryTimer);
  revokeDownloads();
  stage.replaceChildren();
  add("h1", message);
  add("a", "Back to homepage", "cta").href = "/";
}

function expireIfNeeded() {
  if (expiry && expiry <= Date.now()) {
    showUnavailable("This download has expired");
    expiry = 0;
    void readResult(id).catch(() => {});
    return true;
  }
  return false;
}

function formatBytes(bytes) {
  return bytes >= 1048576
    ? `${(bytes / 1048576).toFixed(2)} MB`
    : `${(bytes / 1024).toFixed(2)} KB`;
}

async function showResult() {
  try {
    if (!validId.test(id ?? "")) throw new Error("Missing result");
    const data = await readResult(id);
    if (!data?.outputs?.length || !Object.hasOwn(titles, data.tool))
      throw new Error("Missing result");
    expiry = resultExpiresAt(data);
    if (expireIfNeeded()) return;
    expiryTimer = setTimeout(expireIfNeeded, expiry - Date.now());
    const outputs = data.outputs.map((output) => ({
      name: output.name,
      blob: output.blob ?? new Blob([output.bytes], { type: output.type }),
    }));
    stage.replaceChildren();
    add("h1", titles[data.tool]);
    const actions = add("div", "", "tx-actions");
    const back = add("a", "", "tx-back");
    back.innerHTML =
      '<svg viewBox="0 0 24 24" width="24" height="24" aria-hidden="true"><path d="M20 12H4M11 5L4 12L11 19" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"/></svg>';
    back.href = "/" + data.tool.toLowerCase().replaceAll(" ", "-") + "/";
    back.setAttribute("aria-label", "Back to " + data.tool);
    const list = add("div", "", "tx-files", actions);
    for (const { name, blob } of outputs) {
      const label =
        outputs.length === 1
          ? blob.type === "application/pdf"
            ? "PDF"
            : "image"
          : name;
      const link = add("a", `Download ${label} ↓`, "cta", list);
      link.href = URL.createObjectURL(blob);
      urls.push(link.href);
      link.download = name;
      link.onclick = (event) => {
        if (expireIfNeeded()) event.preventDefault();
      };
    }
    const total = outputs.reduce(
      (bytes, output) => bytes + output.blob.size,
      0,
    );
    if (data.tool === "PDF Compressor") {
      const saved = Math.max(
        0,
        Math.min(100, Math.round(100 * (1 - total / data.original))),
      );
      const ring = add("div", "", "tx-ring");
      ring.style.setProperty("--saved", saved + "%");
      add("strong", saved + "%", null, ring);
      add("small", "Saved", null, ring);
      add("p", `Your PDF is now ${saved}% smaller!`);
      add("p", `${formatBytes(data.original)} → ${formatBytes(total)}`);
    } else {
      const title =
        outputs.length === 1 ? outputs[0].name : `${outputs.length} files`;
      const pages = data.pages ? ` · ${data.pages} pages` : "";
      add("p", `${title} · ${formatBytes(total)}${pages}`);
    }
  } catch {
    showUnavailable("No files ready to download");
  }
}

window.addEventListener("pagehide", (event) => {
  if (!event.persisted) revokeDownloads();
});
window.addEventListener("pageshow", expireIfNeeded);
document.addEventListener("visibilitychange", () => {
  if (!document.hidden) expireIfNeeded();
});
void showResult();
