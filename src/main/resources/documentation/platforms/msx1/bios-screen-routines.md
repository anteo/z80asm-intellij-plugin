---
id: msx1-bios-screen-routines
title: Screen Mode Initialization BIOS Routines
summary: INITXT ($006C), INIT32 ($006F), INIGRP ($0072), INIMLT ($0075) initialize screen modes 0, 1, 2, 3.
aliases: INITXT, INIT32, INIGRP, INIMLT, $006C, $006F, $0072, $0075
banner: "<b>MSX Screen Initialization BIOS Calls</b>"
---

<table>
    <tr><th>Routine</th><th>Address</th><th>Function</th><th>Screen Mode</th></tr>
    <tr><td><b>INITXT</b></td><td><code>$006C</code></td><td>Initializes Text 40x24 mode</td><td>Screen 0</td></tr>
    <tr><td><b>INIT32</b></td><td><code>$006F</code></td><td>Initializes Text 32x24 mode with sprites</td><td>Screen 1</td></tr>
    <tr><td><b>INIGRP</b></td><td><code>$0072</code></td><td>Initializes Graphics 256x192 bitmap mode</td><td>Screen 2</td></tr>
    <tr><td><b>INIMLT</b></td><td><code>$0075</code></td><td>Initializes Multicolor 64x48 block mode</td><td>Screen 3</td></tr>
    <tr><td><b>DISSCR</b></td><td><code>$0041</code></td><td>Disables screen display (blanks to border color)</td><td>All</td></tr>
    <tr><td><b>ENASCR</b></td><td><code>$0044</code></td><td>Enables screen display</td><td>All</td></tr>
</table>
