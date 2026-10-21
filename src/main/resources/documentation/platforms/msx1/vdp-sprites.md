---
id: msx1-vdp-sprites
title: VDP Sprites (Sprite Attribute & Pattern Tables)
summary: Sprite Y/X/Name/Color attribute entries, the Early Clock bit, the $D0 terminator, the 4-sprites-per-line limit and 16x16 pattern layout.
aliases: SPRITE, SAT, SPRITE_ATTRIBUTE_TABLE, SPRITE_PATTERN_TABLE, SPRITE_GENERATOR_TABLE, SPRITE_Y, SPRITE_X, EARLY_CLOCK, EC_BIT, SPRITE_TERMINATOR, $D0
banner: "<b>VDP Sprites</b> (32 sprites, 8&times;8 / 16&times;16, 4 per scanline)"
---

Sprites are hardware objects whose position is set by two bytes in VRAM, giving pixel-accurate movement without touching the background. There are **32 sprites**, each with its own display plane; sprites are available in every mode **except Text (Screen 0)**. Each sprite plane is a single colour with transparent "off" pixels.

### The 35 Display Planes

Priority, highest first:

<table>
    <tr><th>Planes</th><th>Content</th></tr>
    <tr><td>0 - 31</td><td>Sprite 0 (highest priority) down to Sprite 31 (lowest priority)</td></tr>
    <tr><td>34</td><td>Pattern Plane (the text/graphics picture)</td></tr>
    <tr><td>35</td><td>Backdrop (the border, from R#7 bits 3-0)</td></tr>
</table>

A plane only shows through where every plane in front of it is transparent. A second (slave) VDP can show through as an additional lowest-priority plane when R#0 bit 0 enables the external plane.

### Sprite Attribute Table (Base = R#5)

Four bytes per sprite, **128 bytes** for all 32 sprites. Entry 0 is the highest priority sprite; entry 31 the lowest.

<table>
    <tr><th>Byte</th><th>Name</th><th>Description</th></tr>
    <tr><td><b>0</b></td><td>Y</td><td>Vertical position. `$FF` (-1) butts the sprite against the top; `$C0` (-64) hides even a 32&times;32 sprite. `$BF` (191) pushes it off the bottom.</td></tr>
    <tr><td><b>1</b></td><td>X</td><td>Horizontal position. `$00` is the left edge, `$FF` pushes it off the right edge.</td></tr>
    <tr><td><b>2</b></td><td>Name</td><td>Index into the Sprite Pattern Table, in units of 8 bytes.</td></tr>
    <tr><td><b>3</b></td><td>Color / EC</td><td>Bits 3-0: sprite colour (any of the 16 VDP colours). Bit 7: Early Clock. Bits 6-4 are unused and must be 0.</td></tr>
</table>

- **Early Clock (EC, bit 7 of byte 3):** shifts the sprite 32 pixels to the **left**. Combined with X values `$00`-`$1F` this bleeds a sprite on and off the left edge (needed for wrap-around scrollers).
- **Sprite name granularity is 8 bytes**, even for 16&times;16 sprites. A 16&times;16 sprite name must therefore be a multiple of 4 (`$00`, `$04`, `$08`, `$0C`, ...): the VDP takes the pointed-to 8-byte block plus the next three.
- **Animation** is therefore just cycling the name byte through the pattern stages - Y/X stay put.

### Sprite Pattern Table (Base = R#6)

Up to 2048 bytes at a 2K boundary. Sprites are **not** affected by the graphics mode:

<table>
    <tr><th>Sprite size (R#1 bit 1)</th><th>Bytes per sprite</th><th>Patterns available</th></tr>
    <tr><td>8&times;8 (SIZE = 0)</td><td>8</td><td>256</td></tr>
    <tr><td>16&times;16 (SIZE = 1)</td><td>32 (4 &times; 8)</td><td>64</td></tr>
</table>

- All pixels that are **1** take the single colour from the attribute entry; all **0** pixels are automatically transparent.
- Magnify (R#1 bit 0) doubles both dimensions: 8&times;8 &rarr; 16&times;16, 16&times;16 &rarr; 32&times;32.
- A 16&times;16 sprite's 32 bytes are stored as four 8&times;8 patterns in this order: **upper left, lower left, upper right, lower right**.

<pre><code>; Sprite attribute entry for a 16x16 sprite in colour 5 (light blue)
    db  $60        ; Y = $60 (96)
    db  $40        ; X = $40 (64)
    db  $00        ; Name = pattern block 0
    db  $05        ; Colour = 5, Early Clock off</code></pre>

### Limits and Status Flags

- **Maximum 4 sprites per horizontal line.** A 5th and beyond are drawn transparent, and the number of the first dropped sprite appears in status register bits S#3 - S#0 with S#4 (5S) set.
- **Coincidence** (status S#5) is set when any two active sprites overlap by a pixel, but does not say which pair - the VDP cannot help you identify them beyond that.
- **Terminator `$D0`:** a Y value of `$D0` ends sprite processing. That sprite and all lower-priority ones are not displayed, and they are excluded from coincidence checking. Use it to hide unused sprites cheaply.

<pre><code>; Hide all sprites: put the terminator in the first entry
    ld   hl, $1B00  ; Sprite Attribute Table base (from R#5)
    ld   (hl), $D0</code></pre>