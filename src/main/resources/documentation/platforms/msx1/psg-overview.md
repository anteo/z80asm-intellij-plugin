---
id: msx1-psg-overview
title: PSG (AY-3-8910) Sound & I/O Overview
summary: AY-3-8910 Programmable Sound Generator registers and I/O ports ($A0, $A1, $A2).
aliases: AY-3-8910, YM2149, PSG, AY38910, PSG_REG, SOUND
banner: "<b>General Instrument AY-3-8910 / Yamaha YM2149 PSG</b> (I/O Ports: <b>$A0</b>, <b>$A1</b>, <b>$A2</b>)"
---

The **AY-3-8910** provides 3 independent square-wave tone channels (A, B, C), a white noise generator, an envelope generator with 8 selectable wave patterns, and two 8-bit parallel I/O ports (used for joysticks, keyboard, and cassette).

### I/O Ports

<table>
    <tr><th>Port</th><th>R/W</th><th>Description</th></tr>
    <tr><td><code>$A0</code></td><td>Write</td><td><b>PSG Register Latch</b> (Select register 0 to 15)</td></tr>
    <tr><td><code>$A1</code></td><td>Write</td><td><b>PSG Write Data</b> (Write value to currently selected register)</td></tr>
    <tr><td><code>$A2</code></td><td>Read</td><td><b>PSG Read Data</b> (Read value from currently selected register)</td></tr>
</table>

### PSG Registers Map

<table>
    <tr><th>Reg</th><th>Description</th><th>Range / Bits</th></tr>
    <tr><td><b>R0, R1</b></td><td>Channel A Pitch (Fine / Coarse)</td><td>12-bit period (R0 = 8 bits, R1 = 4 bits)</td></tr>
    <tr><td><b>R2, R3</b></td><td>Channel B Pitch (Fine / Coarse)</td><td>12-bit period (R2 = 8 bits, R3 = 4 bits)</td></tr>
    <tr><td><b>R4, R5</b></td><td>Channel C Pitch (Fine / Coarse)</td><td>12-bit period (R4 = 8 bits, R5 = 4 bits)</td></tr>
    <tr><td><b>R6</b></td><td>Noise Period</td><td>5-bit noise frequency divider (0-31)</td></tr>
    <tr><td><b>R7</b></td><td>Mixer / Output Control</td><td>Tone &amp; Noise enable flags for Ch A, B, C; I/O Port directions</td></tr>
    <tr><td><b>R8, R9, R10</b></td><td>Channel A, B, C Amplitude</td><td>Bits 3-0: Fixed volume (0-15); Bit 4: 1 = Use Envelope generator</td></tr>
    <tr><td><b>R11, R12</b></td><td>Envelope Period (Fine / Coarse)</td><td>16-bit envelope frequency (R11 = low 8 bits, R12 = high 8 bits)</td></tr>
    <tr><td><b>R13</b></td><td>Envelope Shape / Cycle</td><td>Bits 3-0: Waveform pattern (Attack, Decay, Sustain, Repeat)</td></tr>
    <tr><td><b>R14, R15</b></td><td>I/O Port A, Port B Data</td><td>Joystick triggers/directions, Kana LED, Keyboard matrix</td></tr>
</table>

### PDG Mixer

Controls whether tone and/or noise are routed to channels A, B, and C. **Note:** Active LOW (0 = Enabled, 1 = Disabled / Muted).

<table>
    <tr><th>Bit 7</th><th>Bit 6</th><th>Bit 5</th><th>Bit 4</th><th>Bit 3</th><th>Bit 2</th><th>Bit 1</th><th>Bit 0</th></tr>
    <tr align='center'><td>Port B Dir</td><td>Port A Dir</td><td>Noise C</td><td>Noise B</td><td>Noise A</td><td>Tone C</td><td>Tone B</td><td>Tone A</td></tr>
</table>

- **Tone A / B / C (Bits 0, 1, 2):** `0` = Tone enabled on channel; `1` = Tone disabled.
- **Noise A / B / C (Bits 3, 4, 5):** `0` = Noise enabled on channel; `1` = Noise disabled.
- **Port A / B Direction (Bits 6, 7):** `0` = Input mode (standard for MSX joysticks); `1` = Output mode.

**Standard MSX Default:** `10111000b ($B8)` — Tone enabled on Ch A, B, C; Noise disabled; Port A input, Port B output.

### Writing to a PSG Register in Assembly

<pre><code>; Set Channel A Pitch and Volume
    ld a, 0             ; Register 0 (Channel A Tone Fine)
    out ($A0), a
    ld a, 100           ; Frequency divider low byte
    out ($A1), a

    ld a, 8             ; Register 8 (Channel A Amplitude)
    out ($A0), a
    ld a, 15            ; Maximum volume (15)
    out ($A1), a</code></pre>

