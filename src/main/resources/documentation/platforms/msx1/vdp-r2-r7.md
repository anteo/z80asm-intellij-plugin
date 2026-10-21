---
id: msx1-vdp-r2-r7
title: VDP Base Address Registers (R2 - R7)
summary: VDP Base Address Registers R2-R6 (Pattern, Color, Sprite tables) and Register 7 (Backdrop Color).
aliases: VDP_R2, VDP_R3, VDP_R4, VDP_R5, VDP_R6, VDP_R7, RG2SAV, RG7SAV
banner: "<b>VDP Table Base Address &amp; Color Registers (R2 - R7)</b>"
---

<table>
    <tr><th>Reg</th><th>Name</th><th>Base Multiplier</th><th>Description</th></tr>
    <tr><td><b>R2</b></td><td>Pattern Name Table Base</td><td><code>value &times; $400</code></td><td>Base address of screen layout table (e.g. <code>$1800</code> for Screen 2).</td></tr>
    <tr><td><b>R3</b></td><td>Color Table Base</td><td><code>value &times; $40</code></td><td>Base address of color attribute table (<code>$2000</code> in Screen 2: set to <code>$FF</code>).</td></tr>
    <tr><td><b>R4</b></td><td>Pattern Generator Base</td><td><code>value &times; $800</code></td><td>Base address of character bitmap table (<code>$0000</code> in Screen 2: set to <code>$03</code>).</td></tr>
    <tr><td><b>R5</b></td><td>Sprite Attribute Table Base</td><td><code>value &times; $80</code></td><td>Base address of 32-entry sprite attributes (Y, X, pattern, color) (e.g. <code>$1B00</code>).</td></tr>
<tr><td><b>R6</b></td><td>Sprite Generator Base</td><td><code>value &times; $800</code></td><td>Base address of sprite pattern bitmaps (e.g. <code>$3800</code>).</td></tr>
<tr><td><b>R7</b></td><td>Text &amp; Backdrop Color</td><td>Bits 7-4: Text, Bits 3-0: Border</td><td>Text color in Screen 0 (upper nibble) and border/backdrop color (lower nibble).</td></tr>
</table>

### Valid Register Ranges

<table>
    <tr><th>Reg</th><th>Range</th><th>Notes</th></tr>
    <tr><td>R#2</td><td><code>$0 - $0F</code></td><td>Upper 4 bits of the 14-bit address.</td></tr>
    <tr><td>R#3</td><td><code>$00 - $FF</code></td><td>Upper 8 bits. Unused in Text and Multicolor modes.</td></tr>
    <tr><td>R#4</td><td><code>$0 - $07</code></td><td>Upper 3 bits.</td></tr>
    <tr><td>R#5</td><td><code>$00 - $7F</code></td><td>Upper 7 bits.</td></tr>
    <tr><td>R#6</td><td><code>$0 - $07</code></td><td>Upper 3 bits.</td></tr>
    <tr><td>R#7</td><td><code>$00 - $FF</code></td><td>Two 4-bit colour indices.</td></tr>
</table>

### Graphics II Mode Restrictions

In Screen 2 the pattern and colour tables can only live at one of two addresses, so only two register values are legal in each case:

<table>
    <tr><th>Table address</th><th>R#3 (Color)</th><th>R#4 (Pattern)</th></tr>
    <tr><td><code>$0000</code></td><td><code>$7F</code></td><td><code>$03</code></td></tr>
    <tr><td><code>$2000</code></td><td><code>$FF</code></td><td><code>$07</code></td></tr>
</table>

Any other value places the table somewhere the screen cannot address, so the picture will be garbage.

### TMS9918A 16-Color Palette

`0: Transparent`, `1: Black`, `2: Medium Green`, `3: Light Green`, `4: Dark Blue`, `5: Light Blue`, `6: Dark Red`, `7: Cyan`, `8: Medium Red`, `9: Light Red`, `10: Dark Yellow`, `11: Light Yellow`, `12: Dark Green`, `13: Magenta`, `14: Gray`, `15: White`.

Colours are only *assigned* to pattern bits where a table exists:

- **Graphics I** uses a 32-byte color table: byte <code>*n*</code> sets the colours for patterns <code>8n</code> - <code>8n+7</code>. Upper nibble = colour of the 1 bits, lower nibble = colour of the 0 bits. A single byte therefore colours eight whole patterns.
- **Graphics II** uses a 6144-byte color table with **eight bytes per pattern** - one per scanline - so up to two colours per line and 16 colours per pattern.
- **Text** uses no color table at all; the colours live in R#7.
- **Multicolor** uses no color table either: the colour nibbles are the pattern bytes themselves.
