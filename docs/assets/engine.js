import { encodeImage, imageOutput } from "./image-processing.js";

const MAX_FILE_BYTES = 50 * 1024 * 1024;
const MAX_TOTAL_BYTES = 100 * 1024 * 1024;
const MAX_PAGES = 200;
const IMAGE_TOOLS = [
  "JPG to PNG",
  "PNG to JPG",
  "Image Resize",
  "Images to PDF",
];
const PDFJS = new URL("./vendor/pdfjs-6.5.438/", import.meta.url);

function runWorker(input, signal, progress) {
  signal.throwIfAborted();
  return new Promise((resolve, reject) => {
    const worker = new Worker(
      new URL("./processor-worker.js", import.meta.url),
      { type: "module" },
    );
    const finish = (callback, result) => {
      signal.removeEventListener("abort", abort);
      worker.terminate();
      callback(result);
    };
    const abort = () => finish(reject, signal.reason);
    signal.addEventListener("abort", abort, { once: true });
    worker.onmessage = ({ data }) => {
      if (data.progress) progress(data.progress);
      else if (data.error) finish(reject, new Error(data.error));
      else finish(resolve, data.outputs);
    };
    worker.onerror = (event) => {
      event.preventDefault();
      finish(
        reject,
        new Error(
          "Couldn't start file processing. Reload the page and try again.",
        ),
      );
    };
    worker.onmessageerror = () =>
      finish(reject, new Error("Couldn't read the processed files."));
    try {
      worker.postMessage(input);
    } catch (error) {
      finish(reject, error);
    }
  });
}

async function renderPdf(tool, file, options, signal, progress) {
  const pdfjs = await import(new URL("pdf.min.mjs", PDFJS).href);
  const data = new Uint8Array(await file.arrayBuffer());
  signal.throwIfAborted();
  pdfjs.GlobalWorkerOptions.workerSrc = new URL(
    "pdf.worker.min.mjs",
    PDFJS,
  ).href;
  const task = pdfjs.getDocument({
    data,
    cMapUrl: new URL("cmaps/", PDFJS).href,
    cMapPacked: true,
    standardFontDataUrl: new URL("standard_fonts/", PDFJS).href,
    iccUrl: new URL("iccs/", PDFJS).href,
    wasmUrl: new URL("wasm/", PDFJS).href,
    enableXfa: false,
    canvasMaxAreaInBytes: 48_000_000,
  });

  let render;
  let cleanup;
  const destroy = () =>
    (cleanup ??= task.destroy().catch((error) => {
      if (!signal.aborted)
        console.warn("Could not release PDF resources.", error);
    }));
  const abort = () => {
    render?.cancel();
    void destroy();
  };
  signal.addEventListener("abort", abort, { once: true });
  const results = [];
  let outputBytes = 0;
  const compression = {
    Low: { scale: 1.7, quality: 0.85 },
    Medium: { scale: 1.25, quality: 0.65 },
    High: { scale: 0.85, quality: 0.45 },
  };
  const { scale, quality } =
    tool === "PDF to Images"
      ? { scale: 2, quality: 0.95 }
      : (compression[options[0]] ?? compression.Medium);
  try {
    const documentPdf = await task.promise;
    if (!documentPdf.numPages || documentPdf.numPages > MAX_PAGES)
      throw new Error("PDF limit: 200 pages.");
    for (let number = 1; number <= documentPdf.numPages; number++) {
      signal.throwIfAborted();
      progress(`Processing page ${number} of ${documentPdf.numPages}`);
      const page = await documentPdf.getPage(number);
      signal.throwIfAborted();
      const original = page.getViewport({ scale: 1 });
      if (
        !Number.isFinite(original.width * original.height) ||
        original.width <= 0 ||
        original.height <= 0
      ) {
        throw new Error("The PDF contains an invalid page size.");
      }
      const viewport = page.getViewport({
        scale: Math.min(
          scale,
          Math.sqrt(12_000_000 / (original.width * original.height)),
          8192 / Math.max(original.width, original.height),
        ),
      });
      const canvas = document.createElement("canvas");
      try {
        canvas.width = Math.max(1, Math.ceil(viewport.width));
        canvas.height = Math.max(1, Math.ceil(viewport.height));
        const context = canvas.getContext("2d", { alpha: false });
        if (!context) throw new Error("Could not allocate a PDF page canvas.");
        render = page.render({
          canvas,
          canvasContext: context,
          viewport,
          background: "white",
        });
        await render.promise;
        render = null;
        signal.throwIfAborted();
        const blob = await new Promise((resolve, reject) => {
          canvas.toBlob(
            (value) =>
              value
                ? resolve(value)
                : reject(new Error("PDF page encoding failed.")),
            "image/jpeg",
            quality,
          );
        });
        signal.throwIfAborted();
        outputBytes += blob.size;
        if (outputBytes > MAX_TOTAL_BYTES)
          throw new Error("Output exceeds 100 MB. Split the PDF first.");
        results.push({ blob, width: original.width, height: original.height });
      } finally {
        render = null;
        canvas.width = canvas.height = 0;
        if (!signal.aborted) page.cleanup();
      }
    }
    return results;
  } catch (error) {
    signal.throwIfAborted();
    throw error;
  } finally {
    signal.removeEventListener("abort", abort);
    await destroy();
  }
}

async function imagesOnPage(tool, files, scale, signal, progress) {
  if (tool !== "Images to PDF") {
    const image = await encodeImage(files[0], tool, scale, signal);
    if (image.blob.size > MAX_TOTAL_BYTES)
      throw new Error("Output exceeds 100 MB.");
    return [imageOutput(tool, files[0], image)];
  }
  let bytes = 0;
  const pages = [];
  for (const file of files) {
    progress(`Processing image ${pages.length + 1} of ${files.length}`);
    const page = await encodeImage(file, tool, 1, signal);
    bytes += page.blob.size;
    if (bytes > MAX_TOTAL_BYTES)
      throw new Error("Output exceeds 100 MB. Try fewer images.");
    pages.push(page);
  }
  return pages;
}

export async function processFiles(tool, files, options, signal, progress) {
  signal.throwIfAborted();
  if (!files.length || files.length > 50)
    throw new Error("Select between 1 and 50 files.");
  if (
    files.some((file) => file.size > MAX_FILE_BYTES) ||
    files.reduce((bytes, file) => bytes + file.size, 0) > MAX_TOTAL_BYTES
  ) {
    throw new Error("File limit: 50 MB per file, 100 MB total.");
  }
  if (tool === "Merge PDF" && files.length < 2)
    throw new Error("Select at least two PDF files.");

  const name = files[0].name.replace(/\.[^.]+$/, "");
  if (IMAGE_TOOLS.includes(tool)) {
    const scale =
      tool === "Image Resize" ? Number.parseInt(options[0], 10) / 100 : 1;
    const input = { tool, files, options, scale, name: name + ".pdf" };
    if (
      typeof OffscreenCanvas === "function" &&
      typeof createImageBitmap === "function"
    ) {
      const outputs = await runWorker(input, signal, progress);
      if (outputs) return outputs;
    }
    // Browsers with no worker image decoding still use a bounded native canvas.
    const pages = await imagesOnPage(
      tool,
      files,
      options,
      scale,
      signal,
      progress,
    );
    if (tool !== "Images to PDF") return pages;
    return runWorker({ ...input, pages, files: undefined }, signal, progress);
  }

  for (const file of files) {
    signal.throwIfAborted();
    const header = await file.slice(0, 1024).text();
    if (!header.includes("%PDF-")) throw new Error("Choose a valid PDF file.");
  }
  if (tool === "PDF to Images" || tool === "PDF Compressor") {
    const pages = await renderPdf(tool, files[0], options, signal, progress);
    if (tool === "PDF to Images") {
      return pages.map(({ blob }, index) => ({
        blob,
        name: `${name}-${index + 1}.jpg`,
      }));
    }
    const outputs = await runWorker(
      { tool, pages, name: name + "-compressed.pdf" },
      signal,
      progress,
    );
    if (outputs[0].blob.size >= files[0].size) {
      throw new Error(
        "Compression did not reduce this file. Original file retained.",
      );
    }
    return outputs;
  }
  return runWorker({ tool, files, options, name }, signal, progress);
}
