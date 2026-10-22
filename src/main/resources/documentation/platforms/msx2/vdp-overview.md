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

### VDP Control Registers (R#0 – R#23)

The V9938 has 24 control registers (R#0–R#23) plus 15 command registers (R#32–R#46). Registers are written via port `$99`.

#### Mode Registers

<table>
    <tr><th>Reg</th><th>Bits 7–0</th><th>Name</th><th>Description</th></tr>
    <tr><td><code>R#0</code></td><td><code>EV DG IE2 IE1 M5 M4 M3 0</code></td><td>Mode Register 0</td><td>
        <code>EV</code> — External VDP input (for MSX models with video input).<br>
        <code>DG</code> — Digitize mode: 1 = enable digitizer on color bus.<br>
        <code>IE2</code> — Interrupt enable: vertical blanking.<br>
        <code>IE1</code> — Interrupt enable: horizontal blanking.<br>
        <code>M5</code> — Screen mode bit 5 (extended from MSX1 M3).<br>
        <code>M4</code> — Screen mode bit 4 (new for V9938).<br>
        <code>M3</code> — Screen mode bit 3 (same as MSX1).
    </td></tr>
    <tr><td><code>R#1</code></td><td><code>4/16K BL IE0 M1 M2 0 SI MAG</code></td><td>Mode Register 1</td><td>
        <code>4/16K</code> — VRAM size select (MSX1 only; ignored on MSX2).<br>
        <code>BL</code> — Display enable: 1 = on, 0 = off (blank).<br>
        <code>IE0</code> — Interrupt enable: specified scan line.<br>
        <code>M1</code> — Screen mode bit 1 (same as MSX1).<br>
        <code>M2</code> — Screen mode bit 2 (same as MSX1).<br>
        <code>SI</code> — Sprite size: 1 = 16×16, 0 = 8×8.<br>
        <code>MAG</code> — Sprite magnification: 1 = 2× expanded, 0 = normal.
    </td></tr>
    <tr><td><code>R#2</code></td><td><code>A7 A6 A5 A4 A3 A2 A1 A0</code></td><td>Pattern Name Table (low)</td><td>
        Base address (bits 0–7) of the pattern name table in VRAM.<br>
        In bitmap modes (Screen 5–8), this register is repurposed to point directly to the <b>bitmap pixel data</b> instead of a tile map.
    </td></tr>
    <tr><td><code>R#3</code></td><td><code>0 RW A13 A12 A11 A10 A9 A8</code></td><td>Pattern Name Table (high)</td><td>
        Base address (bits 8–14) of the pattern name table. <code>RW</code> = 0 for VRAM, 1 for expansion RAM.<br>
        In bitmap modes (Screen 5–8), together with R#2 it forms a 15-bit address pointing directly to raw pixel data, bypassing the tile system entirely.
    </td></tr>
    <tr><td><code>R#4</code></td><td><code>A7 A6 A5 A4 A3 A2 A1 A0</code></td><td>Pattern Generator Table (low)</td><td>Base address (bits 0–7) of the pattern generator (font) table in VRAM.</td></tr>
    <tr><td><code>R#5</code></td><td><code>0 0 0 0 0 A16 A15 A14</code></td><td>Pattern Generator Table (high)</td><td>Base address (bits 14–16) of the pattern generator table.</td></tr>
    <tr><td><code>R#6</code></td><td><code>A7 A6 A5 A4 A3 A2 A1 A0</code></td><td>Pattern Color Table (low)</td><td>Base address (bits 0–7) of the pattern color table in VRAM.</td></tr>
    <tr><td><code>R#7</code></td><td><code>BC3 BC2 BC1 BC0 PC2 PC1 PC0 PC0</code></td><td>Pattern Color Table (high) &amp; Background</td><td>
        High 4 bits — Background color code (blinking).<br>
        Low 4 bits — Background color code (normal).
    </td></tr>
    <tr><td><code>R#8</code></td><td><code>MS LP TP CB VR 0 SPD BW</code></td><td>Mode Register 2</td><td>
        <code>MS</code> — Mouse enable: 1 = color bus input + mouse, 0 = output.<br>
        <code>LP</code> — Light pen: 1 = enable, 0 = disable.<br>
        <code>TP</code> — Transparent: 1 = palette color 0 is transparent.<br>
        <code>CB</code> — Color bus direction: 1 = input, 0 = output.<br>
        <code>VR</code> — VRAM type: 1 = 64K×1/64K×4, 0 = 16K×1/16K×4.<br>
        <code>SPD</code> — Sprite display: 1 = disable sprites, 0 = enable.<br>
        <code>BW</code> — Black &amp; white: 1 = 32 shades of gray (composite), 0 = color.
    </td></tr>
    <tr><td><code>R#9</code></td><td><code>LN 0 S1 S0 IL EO ¬NT DC</code></td><td>Mode Register 3</td><td>
        <code>LN</code> — Line count: 1 = 212 dots (50 Hz), 0 = 192 dots (60 Hz).<br>
        <code>S1/S0</code> — Simultaneous mode select.<br>
        <code>IL</code> — Interlace: 1 = interlaced (double vertical resolution).<br>
        <code>EO</code> — Even/odd page: 1 = alternate even/odd pages at each V-blank.<br>
        <code>¬NT</code> — Negative logic: 1 = invert display logic.<br>
        <code>DC</code> — Dot clock: 1 = 50 Hz, 0 = 60 Hz.
    </td></tr>
</table>

#### Mode Bit Combinations

The V9938 extends the MSX1 mode bits (M1–M3) with two additional bits (M4–M5) to support Screen 4–8.

<table>
    <tr><th>M1</th><th>M2</th><th>M3</th><th>M4</th><th>M5</th><th>VDP Mode</th><th>MSX Screen</th></tr>
    <tr><td>0</td><td>0</td><td>0</td><td>0</td><td>0</td><td>Graphics 1</td><td>Screen 1</td></tr>
    <tr><td>0</td><td>0</td><td>1</td><td>0</td><td>0</td><td>Graphics 2</td><td>Screen 2</td></tr>
    <tr><td>0</td><td>1</td><td>0</td><td>0</td><td>0</td><td>Graphics 3</td><td>Screen 3</td></tr>
    <tr><td>1</td><td>0</td><td>0</td><td>0</td><td>0</td><td>Text</td><td>Screen 0</td></tr>
    <tr><td>0</td><td>0</td><td>1</td><td>0</td><td>1</td><td>Graphics 4</td><td>Screen 4</td></tr>
    <tr><td>0</td><td>0</td><td>1</td><td>1</td><td>0</td><td>Graphics 5</td><td>Screen 5</td></tr>
    <tr><td>0</td><td>0</td><td>1</td><td>1</td><td>1</td><td>Graphics 6</td><td>Screen 6</td></tr>
    <tr><td>0</td><td>1</td><td>1</td><td>1</td><td>0</td><td>Graphics 7</td><td>Screen 7</td></tr>
    <tr><td>0</td><td>0</td><td>0</td><td>1</td><td>1</td><td>Graphics 8</td><td>Screen 8</td></tr>
</table>

#### Table Address Registers

<table>
    <tr><th>Reg</th><th>Bits 7–0</th><th>Name</th><th>Description</th></tr>
    <tr><td><code>R#10</code></td><td><code>0 0 0 0 0 A16 A15 A14</code></td><td>Color Table (high)</td><td>Base address (bits 14–16) of the color table in VRAM. Low byte is always `$00`.</td></tr>
    <tr><td><code>R#11</code></td><td><code>0 0 0 0 0 0 A16 A15</code></td><td>Sprites Attribute Table (high)</td><td>Base address (bits 15–16) of the sprite attribute table in VRAM.</td></tr>
    <tr><td><code>R#14</code></td><td><code>0 0 0 0 0 A16 A15 A14</code></td><td>VRAM Access Address (high)</td><td>
        Upper address bits (14–16) for direct VRAM read/write operations.<br>
        <code>A16</code> — Bank select: 0 = first 64 KB VRAM, 1 = second 64 KB VRAM (or expansion RAM).<br>
        <code>A15/A14</code> — Bits 15–14 of the 16 KB page within the selected bank.
    </td></tr>
</table>

#### Accessing VRAM Above 64 KB

The V9938 supports up to 128 KB VRAM plus 64 KB expansion RAM (192 KB total). The VDP address counter uses 17 bits (A16–A0), but both 64 KB banks share the same <code>$0000–$FFFF</code> address space. You use the <code>A16</code> bit in <b>R#14</b> to select which bank.

<table>
    <tr><th>Address Range</th><th>Content</th></tr>
    <tr><td><code>$00000–$0FFFF</code></td><td>Video RAM Bank 0 (first 64 KB)</td></tr>
    <tr><td><code>$00000–$0FFFF</code></td><td>Video RAM Bank 1 (second 64 KB, same address space via bank switch)</td></tr>
    <tr><td><code>$10000–$1FFFF</code></td><td>Expansion RAM (64 KB)</td></tr>
</table>

To access the upper 64 KB VRAM bank:

1. **Set A16–A14 via R#14.** Write register number 14 to port <code>$99</code>, then write the value with <code>A16=1</code> to select the upper bank. For example, <code>$08</code> sets A16=1, A15=0, A14=0 (address <code>$10000</code>).
2. **Set A7–A0.** Write the low byte of the address to port <code>$99</code>.
3. **Set A13–A8 with R/W bit.** Write bits A13–A8 to port <code>$99</code> with the read/write bit (bit 0 = 1 for write, 0 for read).
4. **Read/write data.** Use port <code>$98</code> for data transfer.

Example: writing to VRAM address <code>$12345</code> (in the upper 64 KB bank):

```
; Address $12345: A16=1, A15=0, A14=0, A13=1, A12=0, A11=0, A10=1, A9=0, A8=0
; A7=1, A6=1, A5=0, A4=0, A3=1, A2=0, A1=0, A0=1

OUT $99, 14         ; Select register R#14
OUT $99, $08        ; A16=1, A15=0, A14=0 → upper 64 KB bank
OUT $99, $45        ; Low byte of address (A7–A0)
OUT $99, $25 | 1    ; A13–A8 = $25, bit 0 = 1 for write
OUT $98, data       ; Data goes to port $98
```

The VDP <b>display</b> always reads from the first 64 KB VRAM (bank 0). The second 64 KB is used for <b>double buffering</b> — render to the upper bank during V-blank, then use VDP copy commands (HMMC, LMMC, etc.) to transfer data between banks.

#### Special Function Registers

<table>
    <tr><th>Reg</th><th>Bits 7–0</th><th>Name</th><th>Description</th></tr>
    <tr><td><code>R#12</code></td><td><code>T23 T22 T21 T20 BC3 BC2 BC1 BC0</code></td><td>Text Blink Color</td><td>
        High 4 bits — Blinking color for text attributes.<br>
        Low 4 bits — Normal (non-blinking) text background color.
    </td></tr>
    <tr><td><code>R#13</code></td><td><code>ON3 ON2 ON1 ON0 OF3 OF2 OF1 OF0</code></td><td>Blinking / Page Timing</td><td>
        High 4 bits (<code>ON0–ON3</code>) — Even page display time (in V-blank intervals).<br>
        Low 4 bits (<code>OF0–OF3</code>) — Odd page display time. Used for double-buffering with EO bit in R#9.
    </td></tr>
</table>

#### Access Registers

<table>
    <tr><th>Reg</th><th>Bits 7–0</th><th>Name</th><th>Description</th></tr>
    <tr><td><code>R#15</code></td><td><code>0 0 0 0 S3 S2 S1 S0</code></td><td>Status Register Pointer</td><td>Selects which status register (S#0–S#9) to read via port `$99`.</td></tr>
    <tr><td><code>R#16</code></td><td><code>0 0 0 0 C3 C2 C1 C0</code></td><td>Color Palette Address</td><td>Selects palette register (P#0–P#15) for subsequent write to port `$9A`.</td></tr>
    <tr><td><code>R#17</code></td><td><code>AII 0 RS5 RS4 RS3 RS2 RS1 RS0</code></td><td>Control Register Pointer</td><td>
        Sets the target register for indirect writes via port `$9B`.<br>
        <code>AII</code> — Auto-increment inhibit: 1 = stop auto-increment, 0 = auto-increment after each write.
    </td></tr>
</table>

#### Display Registers

<table>
    <tr><th>Reg</th><th>Bits 7–0</th><th>Name</th><th>Description</th></tr>
    <tr><td><code>R#18</code></td><td><code>V3 V2 V1 V0 H3 H2 H1 H0</code></td><td>Display Adjust</td><td>
        Fine-tunes CRT display position.<br>
        High 4 bits (<code>V0–V3</code>) — Vertical shift (0 = center, 1–7 = up, 8–15 = down).<br>
        Low 4 bits (<code>H0–H3</code>) — Horizontal shift (0 = center, 1–7 = left, 8–15 = right).
    </td></tr>
    <tr><td><code>R#19</code></td><td><code>IL7 IL6 IL5 IL4 IL3 IL2 IL1 IL0</code></td><td>Interrupt Line</td><td>Specifies the scan line number (0–255) that triggers a horizontal scan interrupt when <code>IE0</code> in R#1 is set.</td></tr>
    <tr><td><code>R#20</code></td><td><code>0 0 0 0 0 0 0 0</code></td><td>Color Burst Register 1</td><td>Composite video color burst signal control. Default = `$00`. Setting all three burst registers to 0 disables color burst.</td></tr>
    <tr><td><code>R#21</code></td><td><code>0 0 1 1 1 1 1 1</code></td><td>Color Burst Register 2</td><td>Default = `$3F`. Part of the color burst signal generation for composite output.</td></tr>
    <tr><td><code>R#22</code></td><td><code>0 0 0 0 0 1 0 1</code></td><td>Color Burst Register 3</td><td>Default = `$05`. Completes the color burst signal configuration.</td></tr>
    <tr><td><code>R#23</code></td><td><code>DO7 DO6 DO5 DO4 DO3 DO2 DO1 DO0</code></td><td>Display Offset (Vertical Scroll)</td><td>
        Sets the first VRAM line to display (0–255). The virtual screen is 256 lines; visible area is 192 or 212 lines.<br>
        Used for smooth vertical scrolling. Display wraps cyclically.
    </td></tr>
</table>

> **Note:** Register R#24 does not exist on the V9938. Registers R#25–R#27 were added by the V9958 (MSX2+).

### VDP Command Registers (R#32 – R#46)

Used for hardware-accelerated drawing and memory operations in Screen 4–8 modes.

<table>
    <tr><th>Reg</th><th>Bits 7–0</th><th>Name</th><th>Description</th></tr>
    <tr><td><code>R#32</code></td><td><code>SX7 SX6 SX5 SX4 SX3 SX2 SX1 SX0</code></td><td>Source X (low)</td><td>Low byte of source X coordinate (0–511) for copy/search commands.</td></tr>
    <tr><td><code>R#33</code></td><td><code>0 0 0 0 0 0 0 SX8</code></td><td>Source X (high)</td><td>Bit 8 of source X coordinate.</td></tr>
    <tr><td><code>R#34</code></td><td><code>SY7 SY6 SY5 SY4 SY3 SY2 SY1 SY0</code></td><td>Source Y (low)</td><td>Low byte of source Y coordinate (0–1023) for copy/search commands.</td></tr>
    <tr><td><code>R#35</code></td><td><code>0 0 0 0 0 0 SY9 SY8</code></td><td>Source Y (high)</td><td>Bits 8–9 of source Y coordinate.</td></tr>
    <tr><td><code>R#36</code></td><td><code>DX7 DX6 DX5 DX4 DX3 DX2 DX1 DX0</code></td><td>Destination X (low)</td><td>Low byte of destination X coordinate (0–511).</td></tr>
    <tr><td><code>R#37</code></td><td><code>0 0 0 0 0 0 0 DX8</code></td><td>Destination X (high)</td><td>Bit 8 of destination X coordinate.</td></tr>
    <tr><td><code>R#38</code></td><td><code>DY7 DY6 DY5 DY4 DY3 DY2 DY1 DY0</code></td><td>Destination Y (low)</td><td>Low byte of destination Y coordinate (0–1023).</td></tr>
    <tr><td><code>R#39</code></td><td><code>0 0 0 0 0 0 DY9 DY8</code></td><td>Destination Y (high)</td><td>Bits 8–9 of destination Y coordinate.</td></tr>
    <tr><td><code>R#40</code></td><td><code>NX7 NX6 NX5 NX4 NX3 NX2 NX1 NX0</code></td><td>Number of Dots X (low)</td><td>Low byte of rectangle width in dots (1–512).</td></tr>
    <tr><td><code>R#41</code></td><td><code>0 0 0 0 0 0 0 NX8</code></td><td>Number of Dots X (high)</td><td>Bit 8 of rectangle width.</td></tr>
    <tr><td><code>R#42</code></td><td><code>NY7 NY6 NY5 NY4 NY3 NY2 NY1 NY0</code></td><td>Number of Dots Y (low)</td><td>Low byte of rectangle height in dots (1–1024).</td></tr>
    <tr><td><code>R#43</code></td><td><code>0 0 0 0 0 0 NY9 NY8</code></td><td>Number of Dots Y (high)</td><td>Bits 8–9 of rectangle height.</td></tr>
    <tr><td><code>R#44</code></td><td><code>CH3 CH2 CH1 CH0 CL3 CL2 CL1 CL0</code></td><td>Color Register</td><td>
        High 4 bits (<code>CH0–CH3</code>) — High color code for PSET/LINE/HMMV/LMMV commands.<br>
        Low 4 bits (<code>CL0–CL3</code>) — Low color code (boundary color for SRCH).
    </td></tr>
    <tr><td><code>R#45</code></td><td><code>0 MXC MXD MXS DIY DIX EQ MA</code></td><td>Argument Register</td><td>
        <code>MXC</code> — Mask with color 0 (destination).<br>
        <code>MXD</code> — Mask with color 0 (source).<br>
        <code>MXS</code> — Mask with sprite color.<br>
        <code>DIY</code> — Invert Y direction.<br>
        <code>DIX</code> — Invert X direction.<br>
        <code>EQ</code> — Logical operation select.<br>
        <code>MA</code> — Magnification for HMMV/LMMV.
    </td></tr>
    <tr><td><code>R#46</code></td><td><code>CM3 CM2 CM1 CM0 LO3 LO2 LO1 LO0</code></td><td>Command Register</td><td>
        High 4 bits — Command code (HMMC, YMMM, HMMM, HMMV, LMMC, LMCM, LMMM, LMMV, LINE, SRCH, PSET, POINT, STOP).<br>
        Low 4 bits — Logical operation (AND, OR, XOR, NOT, etc.) for copy commands.
    </td></tr>
</table>

### VDP Status Registers (S#0 – S#9)

Read via port `$99` after selecting the register with R#15.

<table>
    <tr><th>Reg</th><th>Bits 7–0</th><th>Name</th><th>Description</th></tr>
    <tr><td><code>S#0</code></td><td><code>F 5S C 5th sprite number</code></td><td>Status 0</td><td>
        <code>F</code> — Vertical scan interrupt flag (cleared on read).<br>
        <code>5S</code> — 5th/9th sprite flag (too many sprites on one line).<br>
        <code>C</code> — Sprite collision flag.<br>
        Low 5 bits — Number of the 5th (or 9th in G3–G7) sprite.
    </td></tr>
    <tr><td><code>S#1</code></td><td><code>FL LPS ID# FH</code></td><td>Status 1</td><td>
        <code>FL</code> — Light pen flag.<br>
        <code>LPS</code> — Light pen select.<br>
        <code>ID#</code> — Sprite identification number (from POINT command).<br>
        <code>FH</code> — Fifth sprite flag high bit.
    </td></tr>
    <tr><td><code>S#2</code></td><td><code>0 0 0 0 VR HR BD EO CE</code></td><td>Status 2</td><td>
        <code>VR</code> — Vertical blank flag.<br>
        <code>HR</code> — Horizontal scan interrupt flag.<br>
        <code>BD</code> — Boundary color detected (SRCH command).<br>
        <code>EO</code> — Even/odd field flag.<br>
        <code>CE</code> — Command execution: 1 = busy, 0 = ready.
    </td></tr>
    <tr><td><code>S#3</code></td><td><code>X7 X6 X5 X4 X3 X2 X1 X0</code></td><td>Column X (low)</td><td>Low byte of X coordinate for collision, light pen, or POINT result.</td></tr>
    <tr><td><code>S#4</code></td><td><code>1 1 1 1 1 1 1 X8</code></td><td>Column X (high)</td><td>Bit 8 of X coordinate.</td></tr>
    <tr><td><code>S#5</code></td><td><code>Y7 Y6 Y5 Y4 Y3 Y2 Y1 Y0</code></td><td>Row Y (low)</td><td>Low byte of Y coordinate for collision, light pen, or POINT result.</td></tr>
    <tr><td><code>S#6</code></td><td><code>0 0 0 0 0 0 Y9 Y8</code></td><td>Row Y (high)</td><td>Bits 8–9 of Y coordinate.</td></tr>
    <tr><td><code>S#7</code></td><td><code>C7 C6 C5 C4 C3 C2 C1 C0</code></td><td>Color Register</td><td>Color code returned by POINT command.</td></tr>
    <tr><td><code>S#8</code></td><td><code>BX7 BX6 BX5 BX4 BX3 BX2 BX1 BX0</code></td><td>Border X (low)</td><td>Low byte of horizontal border position (for digitizer/mouse).</td></tr>
    <tr><td><code>S#9</code></td><td><code>1 1 1 1 1 1 1 BX8</code></td><td>Border X (high)</td><td>Bit 8 of horizontal border position.</td></tr>
</table>

### MSX 2 Screen Modes

<table>
    <tr><th>Mode</th><th>Resolution</th><th>Colors</th><th>Memory / Line</th></tr>
    <tr><td><b>Screen 5</b></td><td>256 &times; 212 / 192</td><td>16 from 512 palette (4bpp)</td><td>128 bytes/line</td></tr>
    <tr><td><b>Screen 6</b></td><td>512 &times; 212 / 192</td><td>4 from 512 palette (2bpp)</td><td>128 bytes/line</td></tr>
    <tr><td><b>Screen 7</b></td><td>512 &times; 212 / 192</td><td>16 from 512 palette (4bpp)</td><td>256 bytes/line</td></tr>
    <tr><td><b>Screen 8</b></td><td>256 &times; 212 / 192</td><td>256 fixed colors (8bpp: GGG/RRR/BB)</td><td>256 bytes/line</td></tr>
</table>
