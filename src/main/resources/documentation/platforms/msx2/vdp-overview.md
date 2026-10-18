---
id: msx2-vdp-overview
title: Yamaha V9938 VDP Overview & Registers
summary: V9938 Enhanced VDP: 128KB VRAM, 512-color palette, Screen 5-8 bitmapped graphics, and hardware drawing commands.
aliases: V9938, MSX2_VDP, SCREEN5, SCREEN6, SCREEN7, SCREEN8
banner: "<b>Yamaha V9938 Video Display Processor</b> (MSX 2 VDP)"
---

The **Yamaha V9938** adds high-resolution bitmap graphics, hardware acceleration commands, customizable RGB palettes (512 total colors), and supports up to 128KB (or 192KB) VRAM.

### V9938 I/O Ports

<table>
    <tr><th>Port</th><th>R/W</th><th>Description</th></tr>
    <tr><td><code>$98</code></td><td>R/W</td><td>VRAM Data port</td></tr>
    <tr><td><code>$99</code></td><td>W</td><td>VDP Register &amp; Command port</td></tr>
    <tr><td><code>$99</code></td><td>R</td><td>Status Registers S#0 - S#9 (selected by R#15)</td></tr>
    <tr><td><code>$9A</code></td><td>W</td><td>Color Palette Data Write (2 bytes: 00000RRR, 00000BBB then 00000GGG)</td></tr>
    <tr><td><code>$9B</code></td><td>W</td><td>Indirect Register Write (auto-increments register index)</td></tr>
</table>

### MSX 2 Screen Modes

<table>
    <tr><th>Mode</th><th>Resolution</th><th>Colors</th><th>Memory / Line</th></tr>
    <tr><td><b>Screen 5</b></td><td>256 &times; 212 / 192</td><td>16 from 512 palette (4bpp)</td><td>128 bytes/line</td></tr>
    <tr><td><b>Screen 6</b></td><td>512 &times; 212 / 192</td><td>4 from 512 palette (2bpp)</td><td>128 bytes/line</td></tr>
    <tr><td><b>Screen 7</b></td><td>512 &times; 212 / 192</td><td>16 from 512 palette (4bpp)</td><td>256 bytes/line</td></tr>
    <tr><td><b>Screen 8</b></td><td>256 &times; 212 / 192</td><td>256 fixed colors (8bpp: GGG/RRR/BB)</td><td>256 bytes/line</td></tr>
</table>
