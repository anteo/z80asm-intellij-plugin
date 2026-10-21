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
    <tr><td><code>$99</code></td><td>Read</td><td><b>VDP Status Register</b> (S#6: Frame Interrupt Flag, S#5: Sprite Coincidence, S#4 + S#3-S#0: 5th Sprite Flag &amp; Number) &mdash; reading it clears all three flags</td></tr>
</table>

### Display Planes and Priority

The picture is built from **35 stacked planes**: 32 sprite planes (sprite 0 = highest priority), then the pattern plane (text/graphics), then the backdrop border. A plane is only visible where every plane in front of it is transparent. A second (slave) VDP can appear as an extra lowest-priority plane when R#0 bit 0 (EXTVID) is set.

### Blanking

Setting R#1 bit 6 (BL) to 0 blanks the sprite and pattern planes but lets the backdrop colour show through - useful for fades. Blanking the display does **not** disturb any table in VRAM, so the picture reappears intact.

### Setting VRAM Access Address

To set the 14-bit VRAM address (`$0000 - $3FFF`):

- **For Reading:** Output low address byte to port `$99`, then output high address byte with bit 6 and 7 cleared (`address & $3F`) to port `$99`.
- **For Writing:** Output low address byte to port `$99`, then output high address byte ORed with `$40` (bit 6 set) to port `$99`.

Writing the address auto-increments it, so a consecutive block can be transferred by setting the address once and then writing/reading the data port. Keep the 14-bit address in range (`$0000 - $3FFF`); it wraps automatically.

### Setting VRAM Addresses

<pre><code>; Set the VRAM address to $20A0 (from the TI guide's worked example)
    ld   a, $A0        ; Low address byte
    out  ($99), a
    ld   a, $20        ; High byte: bits 6-7 must be 0 for a read address...
    out  ($99), a      ; ...set bit 6 ($40) for a write address -> $60
    ld   a, $00        ; Data now goes to / comes from VRAM $20A0
    out  ($98), a</code></pre>

### Writing to VDP Registers

Output the register data value to port `$99`, then output `$80 | register_number` (bit 7 set) to port `$99`.

<pre><code>; Example: Set VDP Register 7 (Backdrop Color) to Dark Blue (4)
    ld a, 4             ; Value: Text color = black, Border = dark blue
    out ($99), a
    ld a, $80 | 7       ; Register 7 command
    out ($99), a</code></pre>
