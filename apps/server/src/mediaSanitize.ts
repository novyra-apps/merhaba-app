/**
 * Metadata stripping for uploaded images.
 *
 * A phone photo carries more than pixels: GPS coordinates, the device model, a capture time, and
 * sometimes a thumbnail of the scene. None of that is needed to show a picture, and all of it is
 * the kind of thing that leaks where someone lives. The server strips it on the way in, so an old
 * app build cannot upload a location just because it did not strip it on the device.
 *
 * The pixels are untouched: no re-encode, so quality and size stay as they were, and there is no
 * decoder to be fooled by a malformed file. Only whole metadata segments and chunks are removed.
 */

export interface StripResult {
  /** The bytes to store. Identical to the input when there was nothing to remove. */
  buffer: Buffer;
  /** Names of the metadata blocks that were removed, for logs and tests. */
  removed: string[];
}

/** JPEG markers that carry identifying metadata rather than image data. */
const JPEG_DROP = new Set([0xe1, 0xed, 0xfe]); // APP1 (Exif, XMP), APP13 (IPTC), COM

function stripJpeg(b: Buffer): StripResult {
  const removed: string[] = [];
  const out: Buffer[] = [b.subarray(0, 2)]; // SOI
  let i = 2;
  while (i + 4 <= b.length) {
    if (b[i] !== 0xff) break; // not a marker: stop and keep the rest as it is
    const marker = b[i + 1]!;
    if (marker === 0xda) { // start of scan: everything after this is entropy-coded image data
      out.push(b.subarray(i));
      return { buffer: Buffer.concat(out), removed };
    }
    if (marker === 0xd8 || marker === 0x01 || (marker >= 0xd0 && marker <= 0xd7)) { // markers with no payload
      out.push(b.subarray(i, i + 2));
      i += 2;
      continue;
    }
    const len = b.readUInt16BE(i + 2);
    if (len < 2 || i + 2 + len > b.length) break;
    const segment = b.subarray(i, i + 2 + len);
    if (JPEG_DROP.has(marker)) {
      const label = marker === 0xe1
        ? (segment.subarray(4, 10).toString('latin1').startsWith('Exif') ? 'exif' : 'xmp')
        : marker === 0xed ? 'iptc' : 'comment';
      removed.push(label);
    } else {
      out.push(segment);
    }
    i += 2 + len;
  }
  // Truncated or unparsable: return the original rather than a broken image.
  return { buffer: b, removed: [] };
}

/** PNG chunks that hold text, timestamps or an Exif block. */
const PNG_DROP = new Set(['tEXt', 'iTXt', 'zTXt', 'eXIf', 'tIME']);

function stripPng(b: Buffer): StripResult {
  const sig = b.subarray(0, 8);
  const out: Buffer[] = [sig];
  const removed: string[] = [];
  let i = 8;
  while (i + 12 <= b.length) {
    const len = b.readUInt32BE(i);
    const type = b.subarray(i + 4, i + 8).toString('latin1');
    const end = i + 12 + len;
    if (end > b.length) return { buffer: b, removed: [] }; // malformed: keep the original
    if (PNG_DROP.has(type)) removed.push(type.toLowerCase());
    else out.push(b.subarray(i, end));
    i = end;
    if (type === 'IEND') break;
  }
  return { buffer: Buffer.concat(out), removed };
}

/**
 * Strips identifying metadata from a JPEG or PNG. Any other format comes back untouched with an
 * empty list, so a caller can store it and say so.
 */
export function stripImageMetadata(b: Buffer): StripResult {
  if (b.length > 3 && b[0] === 0xff && b[1] === 0xd8 && b[2] === 0xff) return stripJpeg(b);
  if (b.length > 8 && b[0] === 0x89 && b[1] === 0x50 && b[2] === 0x4e && b[3] === 0x47) return stripPng(b);
  return { buffer: b, removed: [] };
}
