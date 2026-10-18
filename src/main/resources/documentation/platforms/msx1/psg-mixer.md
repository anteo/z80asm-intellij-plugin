---
id: msx1-psg-mixer
title: PSG Register 7 (Mixer / I/O Control)
summary: Mixer register enables/disables tone and noise for channels A, B, C (0 = enabled, 1 = disabled).
aliases: PSG_R7, PSG_MIXER, R7_MIXER
banner: "<b>PSG Register 7 (Mixer / Channel Enable Control)</b>"
---

Controls whether tone and/or noise are routed to channels A, B, and C. **Note:** Active LOW (0 = Enabled, 1 = Disabled / Muted).

<table>
    <tr><th>Bit 7</th><th>Bit 6</th><th>Bit 5</th><th>Bit 4</th><th>Bit 3</th><th>Bit 2</th><th>Bit 1</th><th>Bit 0</th></tr>
    <tr align='center'><td>Port B Dir</td><td>Port A Dir</td><td>Noise C</td><td>Noise B</td><td>Noise A</td><td>Tone C</td><td>Tone B</td><td>Tone A</td></tr>
</table>

- **Tone A / B / C (Bits 0, 1, 2):** `0` = Tone enabled on channel; `1` = Tone disabled.
- **Noise A / B / C (Bits 3, 4, 5):** `0` = Noise enabled on channel; `1` = Noise disabled.
- **Port A / B Direction (Bits 6, 7):** `0` = Input mode (standard for MSX joysticks); `1` = Output mode.

**Standard MSX Default:** `10111000b ($B8)` — Tone enabled on Ch A, B, C; Noise disabled; Port A input, Port B output.
