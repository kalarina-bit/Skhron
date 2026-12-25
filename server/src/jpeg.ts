/**
 * Strips all JPEG metadata (EXIF with GPS, XMP, comments) and anything after the end of the image.
 * Returns null if this isn't a complete JPEG.
 */
export function cleanJpeg(b: Uint8Array): Uint8Array | null {
  if (b.length < 4 || b[0] !== 0xff || b[1] !== 0xd8) return null;
  const parts: Uint8Array[] = [b.subarray(0, 2)];
  let i = 2;
  let hasScan = false;
  while (i + 1 < b.length) {
    if (b[i] !== 0xff) return null;
    const marker = b[i + 1]!;
    if (marker === 0xff) { i++; continue; }
    if (marker === 0xd9) {
      if (!hasScan) return null;
      parts.push(b.subarray(i, i + 2));
      return Buffer.concat(parts);
    }
    if (i + 3 >= b.length) return null;
    const len = (b[i + 2]! << 8) | b[i + 3]!;
    let end = i + 2 + len;
    if (len < 2 || end > b.length) return null;
    // APP0 (JFIF) and APP14 (Adobe) affect colours, other APPn and COM are dropped.
    const isMeta = (marker > 0xe0 && marker <= 0xef && marker !== 0xee) || marker === 0xfe;
    if (marker === 0xda) {
      hasScan = true;
      // Entropy-coded data runs until a marker other than FF00 and RST0-RST7.
      while (end + 1 < b.length && !(b[end] === 0xff && b[end + 1] !== 0 && !(b[end + 1]! >= 0xd0 && b[end + 1]! <= 0xd7))) end++;
    }
    if (!isMeta) parts.push(b.subarray(i, end));
    i = end;
  }
  return null;
}
