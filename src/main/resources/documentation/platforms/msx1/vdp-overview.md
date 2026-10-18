---
id: msx1-vdp-overview
title: VDP (TMS9918A) Overview & Ports
summary: TMS9918A Video Display Processor architecture and I/O ports ($98, $99).
aliases: TMS9918A, TMS9918, TMS9928, TMS9929, VDP, VDPDR, VDPSR
banner: "<b>TMS9918A Video Display Processor</b> (I/O Ports: Data <b>$98</b>, Control/Status <b>$99</b>)"
---

The **Texas Instruments TMS9918A** (or TMS9928A/TMS9929A for PAL) is the video display processor for MSX 1 systems. It connects to 16KB of dedicated VRAM and outputs a 256x192 active display with 32 hardware sprites and 15 fixed colors plus transparent.

### I/O Ports

<table>
    <tr><th>Port</th><th>R/W</th><th>Description</th></tr>
    <tr><td><code>$98</code></td><td>Read / Write</td><td><b>VRAM Data Port</b> (read or write bytes to current VRAM address)</td></tr>
    <tr><td><code>$99</code></td><td>Write</td><td><b>VDP Control Port</b> (set VRAM read/write address, or write to VDP register 0-7)</td></tr>
    <tr><td><code>$99</code></td><td>Read</td><td><b>VDP Status Register</b> (S#0: Frame Interrupt Flag, 5th Sprite Flag, 5th Sprite Number)</td></tr>
</table>

### Setting VRAM Access Address

To set the 14-bit VRAM address (`$0000 - $3FFF`):

- **For Reading:** Output low address byte to port `$99`, then output high address byte with bit 6 and 7 cleared (`address & $3F`) to port `$99`.
- **For Writing:** Output low address byte to port `$99`, then output high address byte ORed with `$40` (bit 6 set) to port `$99`.

### Writing to VDP Registers

Output the register data value to port `$99`, then output `$80 | register_number` (bit 7 set) to port `$99`.

<pre><code>; Example: Set VDP Register 7 (Backdrop Color) to Dark Blue (4)
    ld a, 4             ; Value: Text color = black, Border = dark blue
    out ($99), a
    ld a, $80 | 7       ; Register 7 command
    out ($99), a</code></pre>
