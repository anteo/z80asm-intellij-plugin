---
id: msx1-vdp-status-register
title: VDP Status Register (Read Only)
summary: The TMS9918A status register read from port $99 returns the interrupt flag, sprite coincidence flag, fifth sprite flag and the fifth sprite number.
aliases: VDP_STATUS, VDPSR, S0, S1, S5, S6, S7, ISR, F_FLAG, FIFTH_SPRITE, COINCIDENCE
banner: "<b>VDP Status Register</b> (Read from port <b>$99</b>)"
---

Port `$99` returns the **Status Register** when read (writing to `$99` addresses VRAM or registers instead). It is the only readable VDP register and holds four pieces of information:

<table>
    <tr><th>Bit</th><th>Name</th><th>Meaning</th></tr>
    <tr><td><b>S#7</b></td><td>&ndash;</td><td>Unused. Always reads as a value that must be ignored.</td></tr>
    <tr><td><b>S#6</b></td><td>F (Interrupt Flag)</td><td>Set to 1 at the end of the last raster line of the active display, just before vertical retrace. If R#1 bit 5 (GINT) is 1, the INT output goes low while this flag is set.</td></tr>
    <tr><td><b>S#5</b></td><td>C (Coincidence Flag)</td><td>Set to 1 when two or more sprites overlap by at least one pixel.</td></tr>
    <tr><td><b>S#4</b></td><td>5S (Fifth Sprite Flag)</td><td>Set to 1 whenever five or more sprites are active on the same horizontal line. Does not generate an interrupt.</td></tr>
    <tr><td><b>S#3 - S#0</b></td><td>Fifth Sprite Number</td><td>Number of the lowest-priority sprite on the line (0 - 31). Only valid while S#4 is 1.</td></tr>
</table>

### Side Effects of Reading

Reading the status register **clears F, C and 5S**, and is the only way to acknowledge them. Consequence for interrupts:

- **The status register must be read once per frame.** The VDP sets F at the start of VBlank; reading it is what allows the next frame's interrupt to be delivered. If you service a VBlank interrupt without reading port `$99`, the flag stays set and you will not get another interrupt.
- Coincidence and fifth-sprite flags are cleared by the same read, so they are a "latched until polled" indication, not live state.

### Clearing the Flag Without an Interrupt

Writing any byte to R#1 (even the same value) also resets the interrupt flag F to 0. This is occasionally handy when you need to suppress a pending VBlank interrupt.

### Reading the Status Register

<pre><code>; Read the status register and preserve the interrupt flag
    in a, ($99)         ; A = S#7..S#0 -- reading clears F, C and 5S
    and S_STAT_VBLANK   ; keep only S#6
    or a
    ret z               ; zero = not a vertical blank interrupt</code></pre>

### Notes on Coincidence (C)

The VDP reports **only that** sprites coincide, never *which* ones:

- Transparent pixels still count, and sprites partially or fully off-screen are still considered.
- Sprites below an attribute-table terminator of `$D0` are not considered at all.
- If you need the exact pair, test the sprite attribute table yourself rather than relying on C.

### Fifth Sprite and MSX Sprite Limits

A scanline can display at most **4 sprites** at full size. When a 5th (and subsequent) sprite is active on the line, only the four highest-priority sprites are drawn and the rest are rendered transparent; the number of the first dropped sprite appears in S#3 - S#0. On the TMS9918A a further quirk applies in some modes: beyond eight simultaneous sprites, low-priority sprites can appear duplicated.

## Bit Numbering: LSB-First vs TI's Manual

TI's *TMS9918A Programmer's Guide* numbers bits **MSB-first** (`Bit 0 = D7`, `Bit 7 = D0`). Everything in this documentation uses the normal Zilog convention (**bit 0 = LSB**), so translate when cross-referencing the original datasheet:

<table>
    <tr><th>This doc / Z80</th><th>TI manual</th><th>Bit</th></tr>
    <tr><td>Bit 0</td><td>Bit 7</td><td>LSB / D0</td></tr>
    <tr><td>Bit 6</td><td>Bit 1</td><td>D6</td></tr>
    <tr><td>Bit 7</td><td>Bit 0</td><td>MSB / D7</td></tr>
</table>