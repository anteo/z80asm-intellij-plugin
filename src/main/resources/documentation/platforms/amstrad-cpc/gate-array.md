---
id: cpc-gate-array
title: CPC Gate Array ($7Fxx)
summary: Amstrad Gate Array ($7Fxx): Pen selection, color palette (16 colors from 27), ROM banking, and video modes 0, 1, 2.
aliases: GATE_ARRAY, CPC_GA, PALETTE_GA, MODE0, MODE1, MODE2, 7FXX
banner: "<b>Amstrad CPC Gate Array</b> (I/O Port: <code>$7Fxx</code>)"
---

The Custom Gate Array handles ink palette assignment, screen video modes, Upper/Lower ROM bank enabling, and generates 300Hz maskable CPU interrupts.

### Gate Array Commands (Output byte to `$7Fxx`)

- **Select Pen (Bits 7-6 = 00):** `000ppppp` — Selects active pen 0-15 (or border = 16) to change its color ink.
- **Select Color Ink (Bits 7-6 = 01):** `010ccccc` — Assigns one of 27 hardware color inks to the currently selected pen.
- **Select Mode &amp; ROMs (Bits 7-6 = 10):** `100LUMMM`:
    - `MMM` = Video Mode (00: Mode 0 160x200 16-color, 01: Mode 1 320x200 4-color, 10: Mode 2 640x200 2-color).
    - `U` = Upper ROM Enable (0 = Enabled at `$C000-$FFFF`; 1 = Disabled).
    - `L` = Lower ROM Enable (0 = OS ROM Enabled at `$0000-$3FFF`; 1 = Disabled).
