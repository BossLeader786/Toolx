import { encodeImage, imageOutput } from "./image-processing.js";

const MAX_OUTPUT_BYTES = 100 * 1024 * 1024;
const MAX_PAGES = 200;
const PDF_LIBRARY = "./vendor/pdf-lib-1.17.1/pdf-lib.min.mjs";
const progress = (message) => self.postMessage({ progress: message });

function checkOutput(size) {
  if (size > MAX_OUTPUT_BYTES)
    throw new Error("Output exceeds 100 MB. Try fewer files or pages.");
}

function pdfOutput(bytes, name) {
  checkOutput(bytes.length);
  return { blob: new Blob([bytes], { type: "application/pdf" }), name };
}

async function addImage(document, blob, width, height, options) {
  const image = await document.embedJpg(await blob.arrayBuffer());
  let size = [width, height];
  if (options) {
    const [pageSize, orientation] = options;
    const sizes = {
      A4: [595.28, 841.89],
      A3: [841.89, 1190.55],
      Letter: [612, 792],
    };
    size = sizes[pageSize] || size;
    if (
      orientation === "Landscape" ||
      (orientation === "Auto" && width > height)
    ) {
      size = [Math.max(...size), Math.min(...size)];
    } else if (orientation === "Portrait") {
      size = [Math.min(...size), Math.max(...size)];
    }
  }
  const page = document.addPage(size);
  const scale = Math.min(size[0] / image.width, size[1] / image.height);
  const drawnWidth = image.width * scale;
  const drawnHeight = image.height * scale;
  page.drawImage(image, {
    x: (size[0] - drawnWidth) / 2,
    y: (size[1] - drawnHeight) / 2,
    width: drawnWidth,
    height: drawnHeight,
  });
}

async function buildPdf({ tool, files, options, pages, name }) {
  const { PDFDocument } = await import(PDF_LIBRARY);
  const output = await PDFDocument.create();
  if (tool === "Images to PDF" || tool === "PDF Compressor") {
    let imageBytes = 0;
    const count = pages?.length ?? files.length;
    for (let index = 0; index < count; index++) {
      if (!pages) progress(`Processing image ${index + 1} of ${count}`);
      const page = pages?.[index] ?? (await encodeImage(files[index], tool));
      imageBytes += page.blob.size;
      checkOutput(imageBytes);
      if (tool === "PDF Compressor") {
        // Retain the source page size, including its rotated orientation.
        const image = await output.embedJpg(await page.blob.arrayBuffer());
        output.addPage([page.width, page.height]).drawImage(image, {
          x: 0,
          y: 0,
          width: page.width,
          height: page.height,
        });
      } else {
        await addImage(output, page.blob, page.width, page.height, options);
      }
    }
    return [pdfOutput(await output.save(), name)];
  }

  if (tool === "Merge PDF") {
    for (const file of files) {
      const source = await PDFDocument.load(await file.arrayBuffer());
      if (output.getPageCount() + source.getPageCount() > MAX_PAGES) {
        throw new Error("Merged PDF limit: 200 pages.");
      }
      for (const page of await output.copyPages(
        source,
        source.getPageIndices(),
      ))
        output.addPage(page);
    }
    return [pdfOutput(await output.save(), "merged.pdf")];
  }

  const source = await PDFDocument.load(await files[0].arrayBuffer());
  const count = source.getPageCount();
  if (count > MAX_PAGES) throw new Error("PDF limit: 200 pages.");
  if (options[0] === "Page range") {
    const range = options[1].trim().match(/^(\d+)(?:\s*-\s*(\d+))?$/);
    if (!range) throw new Error("Enter a page range, for example 2-5.");
    const first = Number(range[1]);
    const last = Number(range[2] ?? range[1]);
    if (first < 1 || last < first || last > count)
      throw new Error("Page range is outside the document.");
    const indices = Array.from(
      { length: last - first + 1 },
      (_, index) => index + first - 1,
    );
    for (const page of await output.copyPages(source, indices))
      output.addPage(page);
    return [pdfOutput(await output.save(), `${name}-${first}-${last}.pdf`)];
  }

  const results = [];
  let bytes = 0;
  for (let index = 0; index < count; index++) {
    progress(`Splitting page ${index + 1} of ${count}`);
    const single = await PDFDocument.create();
    single.addPage((await single.copyPages(source, [index]))[0]);
    const pdf = await single.save();
    bytes += pdf.length;
    checkOutput(bytes);
    results.push(pdfOutput(pdf, `${name}-${index + 1}.pdf`));
  }
  return results;
}

self.onmessage = async ({ data }) => {
  try {
    const needsImageDecoding =
      !data.pages &&
      ["JPG to PNG", "PNG to JPG", "Image Resize", "Images to PDF"].includes(
        data.tool,
      );
    if (
      needsImageDecoding &&
      (typeof OffscreenCanvas !== "function" ||
        typeof createImageBitmap !== "function" ||
        !new OffscreenCanvas(1, 1).getContext("2d"))
    ) {
      self.postMessage({});
      return;
    }
    let outputs;
    if (
      data.tool === "JPG to PNG" ||
      data.tool === "PNG to JPG" ||
      data.tool === "Image Resize"
    ) {
      const file = data.files[0];
      const image = await encodeImage(file, data.tool, data.scale);
      checkOutput(image.blob.size);
      outputs = [imageOutput(data.tool, file, image)];
    } else {
      outputs = await buildPdf(data);
    }
    self.postMessage({ outputs });
  } catch (error) {
    if (error.name === "ImageDecodeError") self.postMessage({});
    else
      self.postMessage({
        error: error.message || "Processing failed. Please retry.",
      });
  }
};
