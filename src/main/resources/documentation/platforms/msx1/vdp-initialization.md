---
id: msx1-vdp-initialization
title: VDP Initialization (Register Values per Mode)
summary: Ready-made R0-R7 values for Text, Graphics I, Graphics II and Multicolor modes, with the resulting VRAM memory maps.
aliases: VDP_INIT, VDP_INIT_TABLES, VDP_REGISTERS_INIT, GRAPHICS1_INIT, GRAPHICS2_INIT, TEXT_MODE_INIT, MULTICOLOR_INIT
banner: "<b>VDP Initialization</b> (R#0 - R#7 per display mode)"
---

After choosing a display mode and a VRAM memory map, the VDP is brought up by writing the eight registers. The values below are the worked examples from the TMS9918A Programmer's Guide; any other layout works as long as you compute each base address from its register multiplier (see *VDP Base Address Registers*).

The usual order is: set up the VRAM address, write registers 0-7, then fill VRAM. All table values assume **16K VRAM** with the **display enabled**.

### Graphics I Mode (MSX Screen 1) - M1=0, M2=0, M3=0

<table>
    <tr><th>Reg</th><th>Value</th><th>VRAM</th><th>Description</th></tr>
    <tr><td>R#0</td><td><code>$00</code></td><td>&ndash;</td><td>Graphics I, no external video</td></tr>
    <tr><td>R#1</td><td><code>$C0</code></td><td>&ndash;</td><td>16K, display on, interrupts off, 8&times;8 sprites, no magnification</td></tr>
    <tr><td>R#2</td><td><code>$05</code></td><td><code>$1400</code></td><td>Name Table (768 bytes)</td></tr>
    <tr><td>R#3</td><td><code>$80</code></td><td><code>$2000</code></td><td>Color Table (32 bytes, one per 8 patterns)</td></tr>
    <tr><td>R#4</td><td><code>$01</code></td><td><code>$0800</code></td><td>Pattern Generator Table (2048 bytes)</td></tr>
    <tr><td>R#5</td><td><code>$20</code></td><td><code>$1000</code></td><td>Sprite Attribute Table</td></tr>
    <tr><td>R#6</td><td><code>$00</code></td><td><code>$0000</code></td><td>Sprite Pattern Table</td></tr>
    <tr><td>R#7</td><td><code>$01</code></td><td>&ndash;</td><td>Backdrop = black</td></tr>
</table>

Layout: `$0000` sprite patterns, `$0800` pattern table, `$1000` sprite attributes, `$1400` name table, `$2000` color table, rest unused.

### Graphics II Mode (MSX Screen 2) - M1=0, M2=0, M3=1

<table>
    <tr><th>Reg</th><th>Value</th><th>VRAM</th><th>Description</th></tr>
    <tr><td>R#0</td><td><code>$02</code></td><td>&ndash;</td><td>Graphics II, no external video</td></tr>
    <tr><td>R#1</td><td><code>$C2</code></td><td>&ndash;</td><td>16K, display on, interrupts off, 16&times;16 sprites, no magnification</td></tr>
    <tr><td>R#2</td><td><code>$0E</code></td><td><code>$3800</code></td><td>Name Table (768 bytes)</td></tr>
    <tr><td>R#3</td><td><code>$FF</code></td><td><code>$2000</code></td><td>Color Table (6144 bytes, 8 bytes per pattern)</td></tr>
    <tr><td>R#4</td><td><code>$03</code></td><td><code>$0000</code></td><td>Pattern Generator Table (6144 bytes)</td></tr>
    <tr><td>R#5</td><td><code>$76</code></td><td><code>$3B00</code></td><td>Sprite Attribute Table</td></tr>
    <tr><td>R#6</td><td><code>$03</code></td><td><code>$1800</code></td><td>Sprite Pattern Table</td></tr>
    <tr><td>R#7</td><td><code>$0F</code></td><td>&ndash;</td><td>Backdrop = white</td></tr>
</table>

Layout: `$0000` pattern table, `$1800` sprite patterns, `$2000` color table, `$3800` name table, `$3B00` sprite attributes.

**The layout used by the MSX BIOS for Screen 2** differs but works identically &ndash; it simply moves the sprite tables above the pattern/name/color region:

<table>
    <tr><th>Reg</th><th>Value</th><th>VRAM</th><th>Description</th></tr>
    <tr><td>R#0</td><td><code>$00</code></td><td>&ndash;</td><td>Graphics II, no external video</td></tr>
    <tr><td>R#1</td><td><code>$E0</code></td><td>&ndash;</td><td>16K, display on, VBlank interrupt on, 8&times;8 sprites</td></tr>
    <tr><td>R#2</td><td><code>$06</code></td><td><code>$1800</code></td><td>Name Table</td></tr>
    <tr><td>R#3</td><td><code>$7F</code></td><td><code>$0000</code></td><td>Color Table</td></tr>
    <tr><td>R#4</td><td><code>$03</code></td><td><code>$0000</code></td><td>Pattern Generator Table</td></tr>
    <tr><td>R#5</td><td><code>$1B</code></td><td><code>$1B00</code></td><td>Sprite Attribute Table</td></tr>
    <tr><td>R#6</td><td><code>$0C</code></td><td><code>$3800</code></td><td>Sprite Pattern Table</td></tr>
    <tr><td>R#7</td><td><code>$02</code></td><td>&ndash;</td><td>Backdrop = medium green</td></tr>
</table>

In Graphics II the pattern and color tables are split into **three 2048-byte blocks**, one per 256&times;64 screen third: name `$00`-`$FF` can only address patterns `$0000`-`$07FF`, `$100`-`$1FF` only `$0800`-`$0FFF`, and so on. The name table always selects *which* third by its high nibble. R#3 and R#4 only have two legal values in this mode: `$7F`/`$FF` for `$0000`/`$2000`.

### Multicolor Mode (MSX Screen 3) - M1=0, M2=1, M3=0

<table>
    <tr><th>Reg</th><th>Value</th><th>VRAM</th><th>Description</th></tr>
    <tr><td>R#0</td><td><code>$00</code></td><td>&ndash;</td><td>Multicolor, no external video</td></tr>
    <tr><td>R#1</td><td><code>$CB</code></td><td>&ndash;</td><td>16K, display on, interrupts off, 16&times;16 sprites, magnified</td></tr>
    <tr><td>R#2</td><td><code>$05</code></td><td><code>$1400</code></td><td>Name Table (768 bytes)</td></tr>
    <tr><td>R#3</td><td><code>&ndash;</code></td><td>&ndash;</td><td>Not used - colours come from the pattern table</td></tr>
    <tr><td>R#4</td><td><code>$01</code></td><td><code>$0800</code></td><td>Pattern Generator Table (2048 bytes)</td></tr>
    <tr><td>R#5</td><td><code>$20</code></td><td><code>$1000</code></td><td>Sprite Attribute Table</td></tr>
    <tr><td>R#6</td><td><code>$00</code></td><td><code>$0000</code></td><td>Sprite Pattern Table</td></tr>
    <tr><td>R#7</td><td><code>$04</code></td><td>&ndash;</td><td>Backdrop = dark blue</td></tr>
</table>

Each name points to an 8-byte block, but only **two bytes** of it are used: byte 0 holds the top-left (bits 7-4) and top-right (bits 3-0) colour, byte 1 the bottom-left and bottom-right colours. Each covers a 4&times;4 pixel area.

### Text Mode (MSX Screen 0) - M1=1, M2=0, M3=0

<table>
    <tr><th>Reg</th><th>Value</th><th>VRAM</th><th>Description</th></tr>
    <tr><td>R#0</td><td><code>$00</code></td><td>&ndash;</td><td>Text, no external video</td></tr>
    <tr><td>R#1</td><td><code>$D0</code></td><td>&ndash;</td><td>16K, display on, interrupts off</td></tr>
    <tr><td>R#2</td><td><code>$02</code></td><td><code>$0800</code></td><td>Name Table (960 bytes = 40 &times; 24)</td></tr>
    <tr><td>R#3</td><td><code>&ndash;</code></td><td>&ndash;</td><td>Not used - colours come from R#7</td></tr>
    <tr><td>R#4</td><td><code>$00</code></td><td><code>$0000</code></td><td>Pattern Generator Table (2048 bytes)</td></tr>
    <tr><td>R#5</td><td><code>$20</code></td><td>&ndash;</td><td>Unused (sprites do not exist in Text Mode)</td></tr>
    <tr><td>R#6</td><td><code>$00</code></td><td>&ndash;</td><td>Unused</td></tr>
    <tr><td>R#7</td><td><code>$F5</code></td><td>&ndash;</td><td>White text on light blue</td></tr>
</table>

Define each glyph in a 6&times;8 cell at the **ASCII position** in the pattern table so the name table can be written with plain character codes. The two least significant bits of every pattern byte are ignored by the hardware, so they must be 0; characters are defined in a 6&times;8 cell, leaving two blank pixel columns between glyphs.

### Writing the Registers

<pre><code>; HL = address of the 8 value bytes for R#0..R#7
    ld   b, 8
    ld   c, $99        ; Control port
vdp_regs:
    ld   a, (hl)       ; Register value
    out  ($99), a
    push af
    ld   a, b
    dec  a             ; Register number = 8 - remaining
    dec  a
    or   $80           ; Prefix the register command with bit 7
    out  ($99), a
    pop  af
    inc  hl
    dec  b
    jr   nz, vdp_regs</code></pre>

Set the **VBlank interrupt (R#1 bit 5)** last, once VRAM is filled and the display is ready &ndash; otherwise an interrupt can fire against half-built tables.