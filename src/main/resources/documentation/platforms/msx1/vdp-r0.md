---
id: msx1-vdp-r0
title: VDP Register 0 (Mode Control 1)
summary: VDP Register 0 controls screen mode bit M3 and external video synchronization.
aliases: VDP_R0, VDP_REG0, R0, RG0SAV
banner: "<b>VDP Register 0 (Mode Control 1)</b>"
---

Controls screen mode bit M3 and external video synchronization. Default value in BIOS is stored at system variable `RG0SAV ($F3DF)`.

<table>
    <tr><th>Bit 7</th><th>Bit 6</th><th>Bit 5</th><th>Bit 4</th><th>Bit 3</th><th>Bit 2</th><th>Bit 1</th><th>Bit 0</th></tr>
    <tr align='center'><td>0</td><td>0</td><td>0</td><td>0</td><td>0</td><td>0</td><td>M3</td><td>EXTVID</td></tr>
</table>

- **M3 (Bit 1):** Mode bit 3. Set to 1 for **Screen 2 (Graphics Mode 2)**; 0 for Screen 0, 1, 3. M3 lives here; M1 and M2 live in Register 1.
- **EXTVID (Bit 0):** External video input sync. Set to 1 to sync VDP to external video; 0 for internal sync (standard).

### Mode Bit Combinations

<table>
    <tr><th>M1 (R#1 bit 4)</th><th>M2 (R#1 bit 3)</th><th>M3 (R#0 bit 1)</th><th>VDP Mode</th><th>MSX Screen</th></tr>
    <tr><td>0</td><td>0</td><td>0</td><td>Graphics I</td><td>Screen 1</td></tr>
    <tr><td>0</td><td>0</td><td>1</td><td>Graphics II</td><td>Screen 2</td></tr>
    <tr><td>0</td><td>1</td><td>0</td><td>Multicolor</td><td>Screen 3</td></tr>
    <tr><td>1</td><td>0</td><td>0</td><td>Text</td><td>Screen 0</td></tr>
</table>

All unused bits must be written as 0 - the guide states this is required for compatibility with the later Advanced Video Display Processor (V9938).
