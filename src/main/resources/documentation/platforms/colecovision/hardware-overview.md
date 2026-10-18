---
id: coleco-hardware-overview
title: ColecoVision Memory & Hardware Architecture
summary: ColecoVision memory map, TMS9918A VDP at $BE/$BF, SN76489 Sound at $FF, and Controller ports at $FC/$FF.
aliases: COLECO, COLECOVISION, SN76489, COLECO_PORTS
banner: "<b>ColecoVision Architecture &amp; Memory Map</b>"
---

### Memory Map

<table>
    <tr><th>Address Range</th><th>Description</th></tr>
    <tr><td><code>$0000 - $1FFF</code></td><td>8KB BIOS ROM (System routines &amp; title screen)</td></tr>
    <tr><td><code>$6000 - $7FFF</code></td><td>1KB RAM (mirrored across 8KB address window)</td></tr>
    <tr><td><code>$8000 - $FFFF</code></td><td>32KB Cartridge ROM</td></tr>
</table>

### I/O Ports

<table>
    <tr><th>Port Range</th><th>R/W</th><th>Function</th></tr>
    <tr><td><code>$BE</code></td><td>R/W</td><td>VDP TMS9918A VRAM Data read / write</td></tr>
    <tr><td><code>$BF</code></td><td>R/W</td><td>VDP TMS9918A Control write / Status read</td></tr>
    <tr><td><code>$FF</code></td><td>W</td><td>Texas Instruments SN76489 Digital Sound Generator (DCSG)</td></tr>
    <tr><td><code>$FC</code></td><td>W / R</td><td>Controller 1 / 2 Keypad mode enable &amp; Joystick read</td></tr>
    <tr><td><code>$FF</code></td><td>W / R</td><td>Controller 1 / 2 Keypad read / Fire buttons</td></tr>
</table>
