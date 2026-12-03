"use strict";
/**
 * Generates crisp 81x81 anti-aliased RGBA PNG icons for WeChat Mini Program tabBar.
 * Zero external dependencies — uses built-in Node.js zlib + CRC32.
 */
const fs = require("node:fs");
const path = require("node:path");
const zlib = require("node:zlib");

const OUT_DIR = path.join(__dirname, "..", "assets", "tab");
fs.mkdirSync(OUT_DIR, { recursive: true });

const SIZE = 81;
const SS = 4; // 4x supersampling for crisp anti-aliased edges

function crc32(buf) {
  let c = 0xffffffff;
  for (let i = 0; i < buf.length; i++) {
    c ^= buf[i];
    for (let k = 0; k < 8; k++) c = (c >>> 1) ^ (0xedb88320 & -(c & 1));
  }
  return (c ^ 0xffffffff) >>> 0;
}

function pngChunk(type, data) {
  const len = Buffer.alloc(4);
  len.writeUInt32BE(data.length, 0);
  const typeBuf = Buffer.from(type, "ascii");
  const crcBuf = Buffer.alloc(4);
  crcBuf.writeUInt32BE(crc32(Buffer.concat([typeBuf, data])), 0);
  return Buffer.concat([len, typeBuf, data, crcBuf]);
}

function encodePng(width, height, rgba) {
  const sig = Buffer.from([137, 80, 78, 71, 13, 10, 26, 10]);
  const ihdr = Buffer.alloc(13);
  ihdr.writeUInt32BE(width, 0);
  ihdr.writeUInt32BE(height, 4);
  ihdr[8] = 8; // bit depth
  ihdr[9] = 6; // RGBA
  const raw = Buffer.alloc((width * 4 + 1) * height);
  for (let y = 0; y < height; y++) {
    raw[y * (width * 4 + 1)] = 0;
    rgba.copy(raw, y * (width * 4 + 1) + 1, y * width * 4, (y + 1) * width * 4);
  }
  const idat = zlib.deflateSync(raw, { level: 9 });
  return Buffer.concat([
    sig,
    pngChunk("IHDR", ihdr),
    pngChunk("IDAT", idat),
    pngChunk("IEND", Buffer.alloc(0))
  ]);
}

function distSeg(px, py, x1, y1, x2, y2) {
  const dx = x2 - x1;
  const dy = y2 - y1;
  const len2 = dx * dx + dy * dy || 1;
  let t = ((px - x1) * dx + (py - y1) * dy) / len2;
  t = Math.max(0, Math.min(1, t));
  return Math.hypot(px - (x1 + t * dx), py - (y1 + t * dy));
}

function sdRoundBox(px, py, cx, cy, hx, hy, r) {
  const qx = Math.abs(px - cx) - hx + r;
  const qy = Math.abs(py - cy) - hy + r;
  return Math.hypot(Math.max(qx, 0), Math.max(qy, 0)) + Math.min(Math.max(qx, qy), 0) - r;
}

// Icon SDFs in normalized [0..1] coordinates (return true if filled)
const ICONS = {
  home(x, y, active) {
    const stroke = 0.042;
    const roofL = distSeg(x, y, 0.16, 0.46, 0.5, 0.18) <= stroke;
    const roofR = distSeg(x, y, 0.5, 0.18, 0.84, 0.46) <= stroke;
    if (active) {
      const inRoof = y >= 0.2 && y <= 0.48 && Math.abs(x - 0.5) <= (y - 0.18) * 1.15;
      const inBody = sdRoundBox(x, y, 0.5, 0.63, 0.25, 0.18, 0.05) <= 0;
      const door = sdRoundBox(x, y, 0.5, 0.72, 0.075, 0.11, 0.03) <= 0;
      return (roofL || roofR || inRoof || inBody) && !door;
    }
    const wallL = distSeg(x, y, 0.26, 0.44, 0.26, 0.78) <= stroke;
    const wallR = distSeg(x, y, 0.74, 0.44, 0.74, 0.78) <= stroke;
    const floor = distSeg(x, y, 0.26, 0.78, 0.74, 0.78) <= stroke;
    const door = sdRoundBox(x, y, 0.5, 0.69, 0.08, 0.09, 0.025);
    const doorStroke = Math.abs(door) <= stroke * 0.85 && y <= 0.78;
    return roofL || roofR || wallL || wallR || floor || doorStroke;
  },

  ledger(x, y, active) {
    const stroke = 0.04;
    const box = sdRoundBox(x, y, 0.5, 0.52, 0.32, 0.24, 0.09);
    const pocket = sdRoundBox(x, y, 0.68, 0.52, 0.14, 0.08, 0.05);
    const dot = Math.hypot(x - 0.63, y - 0.52) <= 0.038;
    const topBar = distSeg(x, y, 0.26, 0.24, 0.68, 0.24) <= stroke * 0.85;
    if (active) {
      return (box <= 0 || topBar) && !(Math.abs(pocket) <= 0.025 && x > 0.54) && !dot;
    }
    return Math.abs(box) <= stroke || (Math.abs(pocket) <= stroke * 0.85 && box <= 0.02) || dot || topBar;
  },

  games(x, y, active) {
    const stroke = 0.038;
    const body = sdRoundBox(x, y, 0.5, 0.52, 0.34, 0.2, 0.15);
    const dpadH = distSeg(x, y, 0.28, 0.52, 0.42, 0.52) <= 0.034;
    const dpadV = distSeg(x, y, 0.35, 0.45, 0.35, 0.59) <= 0.034;
    const btnA = Math.hypot(x - 0.64, y - 0.47) <= 0.042;
    const btnB = Math.hypot(x - 0.71, y - 0.56) <= 0.042;
    if (active) {
      return body <= 0 && !dpadH && !dpadV && !btnA && !btnB;
    }
    return Math.abs(body) <= stroke || dpadH || dpadV || btnA || btnB;
  },

  room(x, y, active) {
    const stroke = 0.038;
    const head1 = Math.hypot(x - 0.38, y - 0.35) - 0.115;
    const head2 = Math.hypot(x - 0.66, y - 0.39) - 0.092;
    const body1 = sdRoundBox(x, y, 0.38, 0.67, 0.2, 0.13, 0.11);
    const body2 = sdRoundBox(x, y, 0.67, 0.67, 0.14, 0.11, 0.09);
    if (active) {
      return head1 <= 0 || body1 <= 0 || head2 <= 0 || body2 <= 0;
    }
    return (
      Math.abs(head1) <= stroke ||
      Math.abs(body1) <= stroke ||
      Math.abs(head2) <= stroke * 0.9 ||
      (Math.abs(body2) <= stroke * 0.9 && body1 > 0.02)
    );
  }
};

function renderIcon(fn, rgb, active) {
  const rgba = Buffer.alloc(SIZE * SIZE * 4);
  for (let py = 0; py < SIZE; py++) {
    for (let px = 0; px < SIZE; px++) {
      let hits = 0;
      for (let sy = 0; sy < SS; sy++) {
        for (let sx = 0; sx < SS; sx++) {
          const nx = (px + (sx + 0.5) / SS) / SIZE;
          const ny = (py + (sy + 0.5) / SS) / SIZE;
          if (fn(nx, ny, active)) hits++;
        }
      }
      const alpha = Math.round((hits / (SS * SS)) * 255);
      const off = (py * SIZE + px) * 4;
      rgba[off] = rgb[0];
      rgba[off + 1] = rgb[1];
      rgba[off + 2] = rgb[2];
      rgba[off + 3] = alpha;
    }
  }
  return encodePng(SIZE, SIZE, rgba);
}

const MUTED = [86, 98, 95]; // #56625F
const PRIMARY = [0, 106, 96]; // #006A60

for (const [name, fn] of Object.entries(ICONS)) {
  fs.writeFileSync(path.join(OUT_DIR, `${name}.png`), renderIcon(fn, MUTED, false));
  fs.writeFileSync(path.join(OUT_DIR, `${name}-active.png`), renderIcon(fn, PRIMARY, true));
}
console.log("Generated 8 tabBar PNG icons in", OUT_DIR);
