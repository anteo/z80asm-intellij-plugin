---
id: msx1-vdp-registers
title: VDP Registers
summary: VDP Register list
aliases: VDP_REGISTERS
banner: "<b>VDP Registers</b>"
---

# VDP Register 0

Controls screen mode bit M3 and external video synchronization. Default value in BIOS is stored at system variable `RG0SAV ($F3DF)`.

| Bit 7 | Bit 6 | Bit 5 | Bit 4 | Bit 3 | Bit 2 | Bit 1 | Bit 0 |
|-------|-------|-------|-------|-------|-------|-------|-------|
| 0 | 0 | 0 | 0 | 0 | 0 | M3 | EXTVID |

- **M3 (Bit 1):** Mode bit 3. Set to 1 for **Screen 2 (Graphics Mode 2)**; 0 for Screen 0, 1, 3. M3 lives here; M1 and M2 live in Register 1.
- **EXTVID (Bit 0):** External video input sync. Set to 1 to sync VDP to external video; 0 for internal sync (standard).

### Mode Bit Combinations

| M1 (R#1 bit 4) | M2 (R#1 bit 3) | M3 (R#0 bit 1) | VDP Mode | MSX Screen |
|----------------|----------------|----------------|----------|------------|
| 0 | 0 | 0 | Graphics I | Screen 1 |
| 0 | 0 | 1 | Graphics II | Screen 2 |
| 0 | 1 | 0 | Multicolor | Screen 3 |
| 1 | 0 | 0 | Text | Screen 0 |

All unused bits must be written as 0 - the guide states this is required for compatibility with the later Advanced Video Display Processor (V9938).

# VDP Register 1

Controls primary display settings. Mirrored at system variable `RG1SAV ($F3E0)`.

| Bit 7 | Bit 6 | Bit 5 | Bit 4 | Bit 3 | Bit 2 | Bit 1 | Bit 0 |
|-------|-------|-------|-------|-------|-------|-------|-------|
| 4/16K | BL | GINT | M1 | M2 | 0 | SIZE | MAG |

- **4/16K (Bit 7):** 1 = 16KB VRAM selection (standard for MSX); 0 = 4KB VRAM.
- **BL (Bit 6):** Blank screen. 1 = Display active; 0 = Screen blanked (border color only). Blanking hides the sprite and pattern planes but the backdrop color still shows through, and no VRAM table is destroyed.
- **GINT (Bit 5):** Frame interrupt (VBlank IRQ) enable. 1 = Generate vertical retrace interrupt (50Hz PAL / 60Hz NTSC); 0 = Disable. The interrupt fires at the end of the last active raster line, just before vertical retrace - the ideal moment to update VRAM for the next frame.
- **M1 (Bit 4):** Screen mode bit 1. Set to 1 for **Screen 0 (Text 40x24)**.
- **M2 (Bit 3):** Screen mode bit 2. Set to 1 for **Screen 3 (Multicolor 64x48)**.
- **(Bit 2):** Reserved. Must be written as 0.
- **SIZE (Bit 1):** Sprite size. 1 = 16x16 pixel sprites (32 bytes per sprite); 0 = 8x8 pixel sprites (8 bytes per sprite).
- **MAG (Bit 0):** Sprite magnification. 1 = 2x zoomed sprites (each pixel displayed as 2x2, so 8x8 becomes 16x16 and 16x16 becomes 32x32); 0 = Normal size.

### Interrupt Handling

The VBlank interrupt is level triggered: the INT line goes low and stays low until the **status register is read**. Read port `$99` exactly once per frame, otherwise no further interrupt is delivered. See *VDP Status Register*.

Conveniently, writing any value to Register 1 also clears the pending interrupt flag, which is a quick way to suppress a stray interrupt.

# Registers 2-7

| Reg | Name | Base Multiplier | Description |
|-----|------|-----------------|-------------|
| **R2** | Pattern Name Table Base | `value × $400` | Base address of screen layout table (e.g. `$1800` for Screen 2). |
| **R3** | Color Table Base | `value × $40` | Base address of color attribute table (`$2000` in Screen 2: set to `$FF`). |
| **R4** | Pattern Generator Base | `value × $800` | Base address of character bitmap table (`$0000` in Screen 2: set to `$03`). |
| **R5** | Sprite Attribute Table Base | `value × $80` | Base address of 32-entry sprite attributes (Y, X, pattern, color) (e.g. `$1B00`). |
| **R6** | Sprite Generator Base | `value × $800` | Base address of sprite pattern bitmaps (e.g. `$3800`). |
| **R7** | Text & Backdrop Color | Bits 7-4: Text, Bits 3-0: Border | Text color in Screen 0 (upper nibble) and border/backdrop color (lower nibble). |

### Valid Register Ranges

| Reg | Range | Notes |
|-----|-------|-------|
| R#2 | `$0 - $0F` | Upper 4 bits of the 14-bit address. |
| R#3 | `$00 - $FF` | Upper 8 bits. Unused in Text and Multicolor modes. |
| R#4 | `$0 - $07` | Upper 3 bits. |
| R#5 | `$00 - $7F` | Upper 7 bits. |
| R#6 | `$0 - $07` | Upper 3 bits. |
| R#7 | `$00 - $FF` | Two 4-bit colour indices. |

### Graphics II Mode Restrictions

In Screen 2 the pattern and colour tables can only live at one of two addresses, so only two register values are legal in each case:

| Table address | R#3 (Color) | R#4 (Pattern) |
|---------------|-------------|---------------|
| `$0000` | `$7F` | `$03` |
| `$2000` | `$FF` | `$07` |

Any other value places the table somewhere the screen cannot address, so the picture will be garbage.

### TMS9918A 16-Color Palette

`0: Transparent`, `1: Black`, `2: Medium Green`, `3: Light Green`, `4: Dark Blue`, `5: Light Blue`, `6: Dark Red`, `7: Cyan`, `8: Medium Red`, `9: Light Red`, `10: Dark Yellow`, `11: Light Yellow`, `12: Dark Green`, `13: Magenta`, `14: Gray`, `15: White`.

Colours are only *assigned* to pattern bits where a table exists:

- **Graphics I** uses a 32-byte color table: byte <code>*n*</code> sets the colours for patterns <code>8n</code> - <code>8n+7</code>. Upper nibble = colour of the 1 bits, lower nibble = colour of the 0 bits. A single byte therefore colours eight whole patterns.
- **Graphics II** uses a 6144-byte color table with **eight bytes per pattern** - one per scanline - so up to two colours per line and 16 colours per pattern.
- **Text** uses no color table at all; the colours live in R#7.
- **Multicolor** uses no color table either: the colour nibbles are the pattern bytes themselves.
