---
id: cpc-crtc-overview
title: CRTC (HD6845) Video Controller
summary: Hitachi HD6845 / Motorola 6845 CRTC video controller: Ports $BC00 (select) and $BD00 (data), Registers R0-R17.
aliases: CRTC, HD6845, 6845, CPC_CRTC, BC00, BD00
banner: "<b>Hitachi HD6845 / 6845 CRTC Video Controller</b> (I/O: Select <code>$BC00</code>, Data <code>$BD00</code>)"
---

The CRTC generates video display timing, screen geometry, horizontal/vertical sync, and memory refresh addressing for the Amstrad CPC.

### CRTC Registers Overview

<table>
    <tr><th>Reg</th><th>Name</th><th>Standard Value</th><th>Function</th></tr>
    <tr><td><b>R0</b></td><td>Horizontal Total</td><td>63</td><td>Total characters per scanline minus 1</td></tr>
    <tr><td><b>R1</b></td><td>Horizontal Displayed</td><td>40</td><td>Visible character columns per scanline</td></tr>
    <tr><td><b>R2</b></td><td>Horizontal Sync Position</td><td>46</td><td>Horizontal sync pulse position</td></tr>
    <tr><td><b>R3</b></td><td>Sync Widths</td><td><code>$8E</code></td><td>Horizontal (bits 0-3) and Vertical (bits 4-7) sync pulse widths</td></tr>
    <tr><td><b>R4</b></td><td>Vertical Total</td><td>38</td><td>Total character rows per frame minus 1</td></tr>
    <tr><td><b>R5</b></td><td>Vertical Total Adjust</td><td>0</td><td>Extra raster lines for exact 50Hz timing</td></tr>
    <tr><td><b>R6</b></td><td>Vertical Displayed</td><td>25</td><td>Visible character rows per frame</td></tr>
    <tr><td><b>R7</b></td><td>Vertical Sync Position</td><td>30</td><td>Vertical sync pulse row position</td></tr>
    <tr><td><b>R9</b></td><td>Max Raster Address</td><td>7</td><td>Scanlines per character cell minus 1 (8 lines = 7)</td></tr>
    <tr><td><b>R12, R13</b></td><td>Screen Start Address</td><td><code>$30, $00</code></td><td>Base VRAM address high/low byte (e.g. <code>$C000</code> / 4)</td></tr>
</table>
