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

### TMS9918A 16-Color Palette

`0: Transparent`, `1: Black`, `2: Medium Green`, `3: Light Green`, `4: Dark Blue`, `5: Light Blue`, `6: Dark Red`, `7: Cyan`, `8: Medium Red`, `9: Light Red`, `10: Dark Yellow`, `11: Light Yellow`, `12: Dark Green`, `13: Magenta`, `14: Gray`, `15: White`.
