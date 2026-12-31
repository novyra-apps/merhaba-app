import { describe, expect, it } from 'vitest';
import { stripImageMetadata } from '../src/mediaSanitize.js';

/** A tiny but structurally valid JPEG: SOI, an APP1 Exif block, a comment, a scan, EOI. */
function jpegWithExif(): Buffer {
  const seg = (marker: number, payload: Buffer) => {
    const head = Buffer.alloc(4);
    head[0] = 0xff;
    head[1] = marker;
    head.writeUInt16BE(payload.length + 2, 2);
    return Buffer.concat([head, payload]);
  };
  const exif = seg(0xe1, Buffer.concat([Buffer.from('Exif\0\0', 'latin1'), Buffer.from('MM\0*gps-homelocation', 'latin1')]));
  const comment = seg(0xfe, Buffer.from('shot at home', 'latin1'));
  const sos = Buffer.concat([seg(0xda, Buffer.alloc(6)), Buffer.from([1, 2, 3, 4])]);
  return Buffer.concat([Buffer.from([0xff, 0xd8]), exif, comment, sos, Buffer.from([0xff, 0xd9])]);
}

/** A PNG: signature, IHDR, a tEXt chunk, an eXIf chunk, IDAT, IEND. */
function pngWithText(): Buffer {
  const chunk = (type: string, data: Buffer) => {
    const head = Buffer.alloc(8);
    head.writeUInt32BE(data.length, 0);
    head.write(type, 4, 'latin1');
    const crc = Buffer.alloc(4);
    return Buffer.concat([head, data, crc]);
  };
  return Buffer.concat([
    Buffer.from([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a]),
    chunk('IHDR', Buffer.alloc(13, 1)),
    chunk('tEXt', Buffer.from('Author\0ahmad', 'latin1')),
    chunk('eXIf', Buffer.from('MM\0*gps', 'latin1')),
    chunk('IDAT', Buffer.from([9, 9, 9, 9])),
    chunk('IEND', Buffer.alloc(0)),
  ]);
}

describe('image metadata stripping', () => {
  it('removes the Exif block and the comment from a JPEG and keeps the pixels', () => {
    const before = jpegWithExif();
    const { buffer, removed } = stripImageMetadata(before);
    expect(removed).toEqual(expect.arrayContaining(['exif', 'comment']));
    expect(buffer.includes(Buffer.from('Exif', 'latin1'))).toBe(false);
    expect(buffer.includes(Buffer.from('gps', 'latin1'))).toBe(false);
    expect(buffer.includes(Buffer.from('shot at home', 'latin1'))).toBe(false);
    // Still a JPEG, and the scan data survived byte for byte.
    expect(buffer[0]).toBe(0xff);
    expect(buffer[1]).toBe(0xd8);
    expect(buffer.includes(Buffer.from([0xff, 0xda]))).toBe(true);      // the scan survived
    expect(buffer.includes(Buffer.from([1, 2, 3, 4]))).toBe(true);      // and its data
    expect(buffer[buffer.length - 2]).toBe(0xff);
    expect(buffer[buffer.length - 1]).toBe(0xd9);
    expect(buffer.length).toBeLessThan(before.length);
  });

  it('removes text and Exif chunks from a PNG and keeps IDAT', () => {
    const before = pngWithText();
    const { buffer, removed } = stripImageMetadata(before);
    expect(removed).toEqual(expect.arrayContaining(['text', 'exif']));
    expect(buffer.includes(Buffer.from('Author', 'latin1'))).toBe(false);
    expect(buffer.includes(Buffer.from('IDAT', 'latin1'))).toBe(true);
    expect(buffer.includes(Buffer.from('IHDR', 'latin1'))).toBe(true);
    expect(buffer.includes(Buffer.from('IEND', 'latin1'))).toBe(true);
    expect(buffer.length).toBeLessThan(before.length);
  });

  it('leaves other formats and damaged files exactly as they came in', () => {
    const mp4 = Buffer.concat([Buffer.from([0, 0, 0, 0x18]), Buffer.from('ftypmp42', 'latin1'), Buffer.alloc(20)]);
    expect(stripImageMetadata(mp4)).toEqual({ buffer: mp4, removed: [] });
    const truncated = Buffer.from([0xff, 0xd8, 0xff, 0xe1, 0x00]);
    expect(stripImageMetadata(truncated).buffer).toEqual(truncated);
  });
});
