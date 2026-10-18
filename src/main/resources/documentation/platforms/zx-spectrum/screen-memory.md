---
id: zx-screen-memory
title: Screen Memory Layout ($4000 - $5AFF)
summary: ZX Spectrum screen layout: $4000-$57FF pixel bitmap (interleaved scanlines) and $5800-$5AFF attribute map.
aliases: ZX_SCREEN, ZX_DISPLAY, ATTRIBUTES, ATTRS, SCREEN_RAM
banner: "<b>ZX Spectrum Screen Memory Architecture</b> (<code>$4000 - $5AFF</code>, 6912 Bytes)"
---

The Sinclair ZX Spectrum display consists of a 256&times;192 pixel monochrome bitmap interleaved in memory, accompanied by a 32&times;24 character attribute table controlling color:

### Memory Allocation

- **Pixel Bitmap Area:** `$4000 - $57FF` (6144 bytes). Organised in 3 thirds of 64 scanlines each. Inside each third, scanlines are interleaved in 8-line character cell steps:
    <br><code>Address format: 010T TRRR SSS CCCCC</code> where <code>TT</code>=third (0-2), <code>SSS</code>=character row within third (0-7), <code>RRR</code>=scanline within character (0-7), <code>CCCCC</code>=character column (0-31).
- **Attribute Map Area:** `$5800 - $5AFF` (768 bytes). Linear 32&times;24 grid (1 byte per 8&times;8 pixel cell).

### Attribute Byte Bit Layout

<table>
    <tr><th>Bit 7</th><th>Bit 6</th><th>Bits 5-3</th><th>Bits 2-0</th></tr>
    <tr align='center'><td>FLASH</td><td>BRIGHT</td><td>PAPER (0-7)</td><td>INK (0-7)</td></tr>
</table>

- **FLASH (Bit 7):** 1 = Swap INK and PAPER colors periodically at ~1.5 Hz.
- **BRIGHT (Bit 6):** 1 = Use bright/high-intensity palette; 0 = Normal intensity.
- **PAPER (Bits 5-3):** Background color code (0 = Black, 1 = Blue, 2 = Red, 3 = Magenta, 4 = Green, 5 = Cyan, 6 = Yellow, 7 = White).
- **INK (Bits 2-0):** Foreground color code (0 to 7).
