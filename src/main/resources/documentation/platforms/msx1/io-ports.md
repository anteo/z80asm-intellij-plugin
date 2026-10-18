---
id: msx1-io-ports
title: MSX 1 Primary I/O Port Map
summary: Full I/O port mapping for MSX 1 systems ($98-$9B VDP, $A0-$A2 PSG, $A8-$AB PPI 8255).
aliases: IOPORTS, PORT_MAP, PPI, 8255
banner: "<b>MSX 1 Primary I/O Port Map</b>"
---

<table>
    <tr><th>Port Range</th><th>Device</th><th>Function</th></tr>
    <tr><td><code>$98</code></td><td>VDP TMS9918A</td><td>VRAM Data Read / Write</td></tr>
    <tr><td><code>$99</code></td><td>VDP TMS9918A</td><td>VDP Command / Register Write; Status Read</td></tr>
    <tr><td><code>$9A - $9B</code></td><td>MSX 2 VDP / Expansion</td><td>Palette &amp; Indirect registers (MSX 2+)</td></tr>
    <tr><td><code>$A0</code></td><td>PSG AY-3-8910</td><td>Register Latch select</td></tr>
    <tr><td><code>$A1</code></td><td>PSG AY-3-8910</td><td>PSG Register Data Write</td></tr>
    <tr><td><code>$A2</code></td><td>PSG AY-3-8910</td><td>PSG Register Data Read</td></tr>
    <tr><td><code>$A8</code></td><td>PPI 8255 Port A</td><td>Primary Slot Select (Bits 1-0: Page 0, 3-2: Page 1, 5-4: Page 2, 7-6: Page 3)</td></tr>
    <tr><td><code>$A9</code></td><td>PPI 8255 Port B</td><td>Keyboard Matrix Column Return (Read bits 7-0)</td></tr>
    <tr><td><code>$AA</code></td><td>PPI 8255 Port C</td><td>Keyboard Row Select (Bits 3-0), Cassette Motor (Bit 4), Audio Out (Bit 5), CAPS LED (Bit 6)</td></tr>
    <tr><td><code>$AB</code></td><td>PPI 8255 Control</td><td>PPI Mode Control Register</td></tr>
</table>
