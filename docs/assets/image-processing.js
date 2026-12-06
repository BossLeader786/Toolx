const MAX_PIXELS = 24_000_000;
const MAX_SIDE = 8192;

function imageInfo(bytes) {
  const view = new DataView(bytes.buffer);
  const text = (start, end) =>
    String.fromCharCode(...bytes.subarray(start, end));
  if (
    bytes.length >= 24 &&
    [137, 80, 78, 71, 13, 10, 26, 10].every(
      (value, index) => bytes[index] === value,
    ) &&
    text(12, 16) === "IHDR"
  ) {
    return {
      format: "png",
      width: view.getUint32(16),
      height: view.getUint32(20),
    };
  }

  if (bytes[0] === 255 && bytes[1] === 216 && bytes[2] === 255) {
    let offset = 2;
    while (offset < bytes.length && bytes[offset++] === 255) {
      while (bytes[offset] === 255) offset++;
      const marker = bytes[offset++];
      if (marker === 0xda || marker === 0xd9 || offset + 2 > bytes.length)
        break;
      const length = view.getUint16(offset);
      if (length < 2 || offset + length > bytes.length) break;
      if (
        marker >= 0xc0 &&
        marker <= 0xcf &&
        ![0xc4, 0xc8, 0xcc].includes(marker) &&
        length >= 8
      ) {
        return {
          format: "jpg",
          width: view.getUint16(offset + 5),
          height: view.getUint16(offset + 3),
        };
      }
      offset += length;
    }
  }

  if (text(0, 4) === "RIFF" && text(8, 12) === "WEBP") {
    const chunk = text(12, 16);
    if (chunk === "VP8X" && bytes.length >= 30) {
      const get24 = (offset) =>
        bytes[offset] + (bytes[offset + 1] << 8) + (bytes[offset + 2] << 16);
      return { format: "webp", width: get24(24) + 1, height: get24(27) + 1 };
    }
    if (chunk === "VP8L" && bytes.length >= 25 && bytes[20] === 0x2f) {
      const dimensions = view.getUint32(21, true);
      return {
        format: "webp",
        width: (dimensions & 0x3fff) + 1,
        height: ((dimensions >>> 14) & 0x3fff) + 1,
      };
    }
    if (
      chunk === "VP8 " &&
      bytes.length >= 30 &&
      bytes[23] === 0x9d &&
      bytes[24] === 0x01 &&
      bytes[25] === 0x2a
    ) {
      return {
        format: "webp",
        width: view.getUint16(26, true) & 0x3fff,
        height: view.getUint16(28, true) & 0x3fff,
      };
    }
  }
  throw new Error("Choose a valid image in the supported format.");
}

async function browserImage(file, signal) {
  const url = URL.createObjectURL(file);
  const image = new Image();
  const cancel = () => image.removeAttribute("src");
  signal?.addEventListener("abort", cancel, { once: true });
  try {
    signal?.throwIfAborted();
    image.src = url;
    await image.decode();
    signal?.throwIfAborted();
    return image;
  } catch (error) {
    signal?.throwIfAborted();
    throw new Error("This image is damaged or unsupported.", { cause: error });
  } finally {
    signal?.removeEventListener("abort", cancel);
    URL.revokeObjectURL(url);
  }
}

export async function encodeImage(file, tool, scale = 1, signal) {
  const header = new Uint8Array(await file.slice(0, 32).arrayBuffer());
  // JPEG dimensions may follow EXIF or ICC segments of variable length.
  const bytes =
    header[0] === 255 && header[1] === 216
      ? new Uint8Array(await file.arrayBuffer())
      : header;
  const { format, width, height } = imageInfo(bytes);
  if (
    (tool === "JPG to PNG" && format !== "jpg") ||
    (tool === "PNG to JPG" && format !== "png")
  ) {
    throw new Error("Choose a valid image in the supported format.");
  }
  if (
    !width ||
    !height ||
    width * height > MAX_PIXELS ||
    Math.max(width, height) > MAX_SIDE
  ) {
    throw new Error("Image limit: 24 megapixels and 8192 pixels per side.");
  }

  signal?.throwIfAborted();
  const png =
    tool === "JPG to PNG" || (tool === "Image Resize" && format === "png");
  const type = png ? "image/png" : "image/jpeg";
  let image;
  let canvas;
  try {
    if (typeof document === "undefined") {
      try {
        image = await createImageBitmap(file);
      } catch (error) {
        const decodeError = new Error(
          "Couldn't decode the image in the worker.",
          { cause: error },
        );
        decodeError.name = "ImageDecodeError";
        throw decodeError;
      }
    } else {
      image = await browserImage(file, signal);
    }
    signal?.throwIfAborted();
    const width = Math.max(1, Math.round(image.width * scale));
    const height = Math.max(1, Math.round(image.height * scale));
    // Recheck decoded size and orientation before allocating a canvas.
    if (
      image.width * image.height > MAX_PIXELS ||
      Math.max(image.width, image.height) > MAX_SIDE
    ) {
      throw new Error("Image limit: 24 megapixels and 8192 pixels per side.");
    }
    if (typeof document === "undefined") {
      canvas = new OffscreenCanvas(width, height);
    } else {
      canvas = document.createElement("canvas");
      canvas.width = width;
      canvas.height = height;
    }
    const context = canvas.getContext("2d", { alpha: png });
    if (!context) throw new Error("Could not allocate image canvas.");
    if (!png) {
      context.fillStyle = "white";
      context.fillRect(0, 0, width, height);
    }
    context.drawImage(image, 0, 0, width, height);
    const blob = canvas.convertToBlob
      ? await canvas.convertToBlob({ type, quality: 0.95 })
      : await new Promise((resolve, reject) => {
          canvas.toBlob(
            (result) =>
              result
                ? resolve(result)
                : reject(new Error("Image encoding failed.")),
            type,
            0.95,
          );
        });
    signal?.throwIfAborted();
    return { blob, width, height };
  } finally {
    image?.close?.();
    if (canvas) canvas.width = canvas.height = 0;
  }
}

export function imageOutput(tool, file, { blob }) {
  const base = file.name.replace(/\.[^.]+$/, "");
  const suffix = tool === "Image Resize" ? "-resized" : "";
  const extension = blob.type === "image/png" ? ".png" : ".jpg";
  return { blob, name: base + suffix + extension };
}
