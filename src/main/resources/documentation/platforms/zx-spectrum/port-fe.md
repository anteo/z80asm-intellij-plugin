---
id: zx-port-fe
title: ULA Port $FE (Border, Beeper & Keyboard)
summary: Port $FE controls border color, audio speaker, MIC, and reads 8 half-rows of keyboard matrix.
aliases: PORT_FE, PORT_$FE, ULA_FE, KEYBOARD_FE, BORDER
banner: "<b>ULA Primary I/O Port $FE</b> (Read / Write)"
---

The ULA decodes any even I/O address (bit 0 of port = 0), conventionally accessed via `$FE`.

### Write (Output to Port $FE)

<table>
    <tr><th>Bits 7-5</th><th>Bit 4</th><th>Bit 3</th><th>Bits 2-0</th></tr>
    <tr align='center'><td>Unused</td><td>EAR / Beeper Out</td><td>MIC Output</td><td>Border Color (0-7)</td></tr>
</table>

### Read (Keyboard Matrix &amp; Tape Input via Port $FE)

To read keyboard half-rows, output the row mask on high address byte (`A8 - A15`) and read port `$FE`:

<table>
    <tr><th>Address High</th><th>Keys (Bits 0 to 4: 0 = Pressed, 1 = Released)</th></tr>
    <tr><td><code>$FE (11111110)</code></td><td><b>SHIFT</b> (bit 0), <b>Z</b> (bit 1), <b>X</b> (bit 2), <b>C</b> (bit 3), <b>V</b> (bit 4)</td></tr>
    <tr><td><code>$FD (11111101)</code></td><td><b>A</b> (bit 0), <b>S</b> (bit 1), <b>D</b> (bit 2), <b>F</b> (bit 3), <b>G</b> (bit 4)</td></tr>
    <tr><td><code>$FB (11111011)</code></td><td><b>Q</b> (bit 0), <b>W</b> (bit 1), <b>E</b> (bit 2), <b>R</b> (bit 3), <b>T</b> (bit 4)</td></tr>
    <tr><td><code>$F7 (11110111)</code></td><td><b>1</b> (bit 0), <b>2</b> (bit 1), <b>3</b> (bit 2), <b>4</b> (bit 3), <b>5</b> (bit 4)</td></tr>
    <tr><td><code>$EF (11101111)</code></td><td><b>0</b> (bit 0), <b>9</b> (bit 1), <b>8</b> (bit 2), <b>7</b> (bit 3), <b>6</b> (bit 4)</td></tr>
    <tr><td><code>$DF (11011111)</code></td><td><b>P</b> (bit 0), <b>O</b> (bit 1), <b>I</b> (bit 2), <b>U</b> (bit 3), <b>Y</b> (bit 4)</td></tr>
    <tr><td><code>$BF (10111111)</code></td><td><b>ENTER</b> (bit 0), <b>L</b> (bit 1), <b>K</b> (bit 2), <b>J</b> (bit 3), <b>H</b> (bit 4)</td></tr>
    <tr><td><code>$7F (01111111)</code></td><td><b>SPACE</b> (bit 0), <b>SYM</b> (bit 1), <b>M</b> (bit 2), <b>N</b> (bit 3), <b>B</b> (bit 4)</td></tr>
</table>
