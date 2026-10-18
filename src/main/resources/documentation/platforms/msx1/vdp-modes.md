---
id: msx1-vdp-modes
title: MSX 1 Screen Modes (Screen 0, 1, 2, 3)
summary: TMS9918A Screen Modes: Screen 0 (Text 40), Screen 1 (Text 32), Screen 2 (Graphics 256x192), Screen 3 (Multicolor).
aliases: SCREEN0, SCREEN1, SCREEN2, SCREEN3, GRAPHICS2, TEXT40
banner: "<b>MSX 1 Screen Modes Overview</b>"
---

<table>
    <tr><th>Mode</th><th>VDP Name</th><th>Resolution</th><th>Colors</th><th>Sprites?</th><th>M1, M2, M3</th></tr>
    <tr><td><b>Screen 0</b></td><td>Text Mode 1</td><td>40 &times; 24 chars (6&times;8 font, 240&times;192 px)</td><td>2 (Foreground / Background)</td><td>No</td><td>M1=1, M2=0, M3=0</td></tr>
    <tr><td><b>Screen 1</b></td><td>Text Mode 2</td><td>32 &times; 24 chars (8&times;8 font, 256&times;192 px)</td><td>16 (2 colors per 8-char block)</td><td>Yes</td><td>M1=0, M2=0, M3=0</td></tr>
    <tr><td><b>Screen 2</b></td><td>Graphics Mode 2</td><td>256 &times; 192 pixels (3 zones of 256 chars)</td><td>16 (2 colors per 8x1 pixel row)</td><td>Yes</td><td>M1=0, M2=0, M3=1</td></tr>
    <tr><td><b>Screen 3</b></td><td>Multicolor Mode</td><td>64 &times; 48 color blocks (4&times;4 px each)</td><td>16 colors per block</td><td>Yes</td><td>M1=0, M2=1, M3=0</td></tr>
</table>

### Screen 2 VRAM Memory Layout (Standard Setup)

- **Pattern Generator Table:** `$0000 - $17FF` (6144 bytes: 3 sets of 256 8x8 character tiles for Top, Middle, Bottom thirds).
- **Pattern Name Table:** `$1800 - $1AFF` (768 bytes: 32x24 grid indexed 0..255 per third).
- **Sprite Attribute Table:** `$1B00 - $1B7F` (128 bytes: 32 entries &times; 4 bytes: Y, X, Pattern, Color).
- **Color Table:** `$2000 - $37FF` (6144 bytes: 3 sets of 256 color bytes defining Foreground/Background nibble per 8-pixel scanline).
- **Sprite Generator Table:** `$3800 - $3FFF` (2048 bytes: up to 64 16x16 or 256 8x8 sprite shapes).
