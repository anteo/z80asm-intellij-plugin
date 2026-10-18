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

- **M3 (Bit 1):** Mode bit 3. Set to 1 for **Screen 2 (Graphics Mode 2)**; 0 for Screen 0, 1, 3.
- **EXTVID (Bit 0):** External video input sync. Set to 1 to sync VDP to external video; 0 for internal sync (standard).
