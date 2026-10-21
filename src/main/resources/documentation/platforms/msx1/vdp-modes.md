---
id: msx1-vdp-modes
title: MSX 1 Screen Modes (Screen 0, 1, 2, 3)
summary: TMS9918A Screen Modes: Screen 0 (Text 40), Screen 1 (Text 32), Screen 2 (Graphics 256x192), Screen 3 (Multicolor).
aliases: SCREEN0, SCREEN1, SCREEN2, SCREEN3, GRAPHICS2, TEXT40
banner: "<b>MSX 1 Screen Modes Overview</b>"
---

<table>
    <tr><th>Mode</th><th>VDP Name</th><th>Resolution</th><th>Colors</th><th>Sprites?</th><th>M1, M2, M3</th></tr>
    <tr><td><b>Screen 0</b></td><td>Text Mode 1</td><td>40 &times; 24 chars (6&times;8 font, 240&times;192 px)</td><td>2 (Foreground / Background)</td><td>No</td><td>M1=1, M2=0, M3=0</td></tr>
    <tr><td><b>Screen 1</b></td><td>Text Mode 2</td><td>32 &times; 24 chars (8&times;8 font, 256&times;192 px)</td><td>16 (2 colors per 8-char block)</td><td>Yes</td><td>M1=0, M2=0, M3=0</td></tr>
    <tr><td><b>Screen 2</b></td><td>Graphics Mode 2</td><td>256 &times; 192 pixels (3 zones of 256 chars)</td><td>16 (2 colors per 8x1 pixel row)</td><td>Yes</td><td>M1=0, M2=0, M3=1</td></tr>
    <tr><td><b>Screen 3</b></td><td>Multicolor Mode</td><td>64 &times; 48 color blocks (4&times;4 px each)</td><td>16 colors per block</td><td>Yes</td><td>M1=0, M2=1, M3=0</td></tr>
</table>

### VRAM Tables Used Per Mode

<table>
    <tr><th>Mode</th><th>Name Table</th><th>Pattern Table</th><th>Color Table</th><th>Sprites</th></tr>
    <tr><td><b>Screen 0</b></td><td>960 bytes (40 &times; 24)</td><td>2048 bytes (256 &times; 6&times;8)</td><td>None (R#7)</td><td>No</td></tr>
    <tr><td><b>Screen 1</b></td><td>768 bytes (32 &times; 24)</td><td>2048 bytes (256 &times; 8&times;8)</td><td>32 bytes (one per 8 patterns)</td><td>Yes</td></tr>
    <tr><td><b>Screen 2</b></td><td>768 bytes (32 &times; 24)</td><td>6144 bytes (768 &times; 8&times;8)</td><td>6144 bytes (8 bytes per pattern)</td><td>Yes</td></tr>
    <tr><td><b>Screen 3</b></td><td>768 bytes (64 &times; 48)</td><td>2048 bytes (256 &times; 8&times;8, 2 bytes used)</td><td>None (colours in pattern)</td><td>Yes</td></tr>
</table>

### Name Table Indexing

The name table is a flat array indexed `row * width + column`, where `width` is 32 in Screens 1-3 and 40 in Screen 0. Each byte names one pattern, so the same tile can appear anywhere on screen for free - a defining advantage over a plain bitmap. Scrolling is done by rotating name table columns (8-pixel steps in the graphics modes, 6 pixels horizontally and 8 vertically in Text mode).

### Screen 1 Graphics I Colour Rules

The 32-byte colour table gives only **one byte per eight patterns**, so a tile cannot have per-line colours:

<table>
    <tr><th>Color byte</th><th>Patterns</th><th>Color byte</th><th>Patterns</th></tr>
    <tr><td>0</td><td>0 - 7</td><td>16</td><td>128 - 135</td></tr>
    <tr><td>1</td><td>8 - 15</td><td>17</td><td>136 - 143</td></tr>
    <tr><td>2</td><td>16 - 23</td><td>18</td><td>144 - 151</td></tr>
    <tr><td>3</td><td>24 - 31</td><td>19</td><td>152 - 159</td></tr>
    <tr><td>4</td><td>32 - 39</td><td>20</td><td>160 - 167</td></tr>
    <tr><td>5</td><td>40 - 47</td><td>21</td><td>168 - 175</td></tr>
    <tr><td>6</td><td>48 - 55</td><td>22</td><td>176 - 183</td></tr>
    <tr><td>7</td><td>56 - 63</td><td>23</td><td>184 - 191</td></tr>
    <tr><td>8</td><td>64 - 71</td><td>24</td><td>192 - 199</td></tr>
    <tr><td>9</td><td>72 - 79</td><td>25</td><td>200 - 207</td></tr>
    <tr><td>10</td><td>80 - 87</td><td>26</td><td>208 - 215</td></tr>
    <tr><td>11</td><td>88 - 95</td><td>27</td><td>216 - 223</td></tr>
    <tr><td>12</td><td>96 - 103</td><td>28</td><td>224 - 231</td></tr>
    <tr><td>13</td><td>104 - 111</td><td>29</td><td>232 - 239</td></tr>
    <tr><td>14</td><td>112 - 119</td><td>30</td><td>240 - 247</td></tr>
    <tr><td>15</td><td>120 - 127</td><td>31</td><td>248 - 255</td></tr>
</table>

### Screen 2 VRAM Memory Layout (Standard Setup)

- **Pattern Generator Table:** `$0000 - $17FF` (6144 bytes: 3 sets of 256 8x8 character tiles for Top, Middle, Bottom thirds).
- **Pattern Name Table:** `$1800 - $1AFF` (768 bytes: 32x24 grid indexed 0..255 per third).
- **Sprite Attribute Table:** `$1B00 - $1B7F` (128 bytes: 32 entries &times; 4 bytes: Y, X, Pattern, Color).
- **Color Table:** `$2000 - $37FF` (6144 bytes: 3 sets of 256 color bytes defining Foreground/Background nibble per 8-pixel scanline).
- **Sprite Generator Table:** `$3800 - $3FFF` (2048 bytes: up to 64 16x16 or 256 8x8 sprite shapes).

### Screen 2 Three-Third Pattern Mapping

The pattern and colour tables are split into three 2048-byte blocks, so a name table byte can address a unique pattern **only within the screen third it selects**:

<table>
    <tr><th>Name bytes</th><th>Screen third</th><th>Patterns</th></tr>
    <tr><td><code>$00 - $FF</code></td><td>Top 8 scanline rows</td><td><code>$0000 - $07FF</code></td></tr>
    <tr><td><code>$100 - $1FF</code></td><td>Middle</td><td><code>$0800 - $0FFF</code></td></tr>
    <tr><td><code>$200 - $2FF</code></td><td>Bottom</td><td><code>$1000 - $17FF</code></td></tr>
</table>

Because the colour table mirrors the pattern table block-for-block, each scanline of a Screen 2 tile can have its own pair of colours - up to 16 colours inside a single 8&times;8 tile.

### Screen 0 Text Characters

In Text mode each glyph lives in a 6&times;8 cell and the VDP **ignores the two least significant bits** of every pattern byte, so they should be 0. Placing each font at its ASCII position in the pattern table lets you write character codes straight into the name table (e.g. `$41` = "A", `$20` = space). Most fonts use a 5&times;7 cell inside the 6&times;8 to leave a blank column between characters; special graphics characters can use the full 6&times;8.

### Screen 3 Multicolor Blocks

Each name entry points at an 8-byte block but only the first two bytes matter: the four nibbles are the top-left, top-right, bottom-left and bottom-right colours of the 8&times;8 cell, each covering a 4&times;4 pixel area. Only 16 colours including transparent, and no per-line variation.
