---
id: cpc-firmware-vectors
title: CPC Firmware Jump Vectors
summary: Essential CPC OS Firmware jump vectors: TXT OUTPUT ($BB5A), SCR SET MODE ($BC0E), KM READ CHAR ($BB09).
aliases: TXT_OUTPUT, SCR_SET_MODE, KM_READ_CHAR, GRA_LINE_ABS, MC_BOOT_PROGRAM, $BB5A, $BC0E, $BB09
banner: "<b>Amstrad CPC Firmware Jump Vectors</b> (Low-memory entry points)"
---

<table>
    <tr><th>Vector</th><th>Address</th><th>Parameters</th><th>Description</th></tr>
    <tr><td><b>TXT OUTPUT</b></td><td><code>$BB5A</code></td><td><code>A</code> = Character code</td><td>Outputs character to current text window.</td></tr>
    <tr><td><b>TXT SET CURSOR</b></td><td><code>$BB75</code></td><td><code>H</code> = Column, <code>L</code> = Row</td><td>Positions text cursor.</td></tr>
    <tr><td><b>SCR SET MODE</b></td><td><code>$BC0E</code></td><td><code>A</code> = Screen Mode (0, 1, 2)</td><td>Changes screen video mode.</td></tr>
    <tr><td><b>SCR SET BORDER</b></td><td><code>$BC38</code></td><td><code>B</code> = Ink 1, <code>C</code> = Ink 2</td><td>Sets border color (and flashing inks).</td></tr>
    <tr><td><b>KM READ CHAR</b></td><td><code>$BB09</code></td><td>Output: <code>A</code> = Character, Carry set if key pressed</td><td>Reads a character from keyboard stream without blocking.</td></tr>
    <tr><td><b>KM WAIT CHAR</b></td><td><code>$BB06</code></td><td>Output: <code>A</code> = Character</td><td>Waits until a key is pressed.</td></tr>
    <tr><td><b>GRA LINE ABS</b></td><td><code>$BBF6</code></td><td><code>DE</code> = Target X, <code>HL</code> = Target Y</td><td>Draws line from graphic cursor to (X, Y).</td></tr>
    <tr><td><b>MC BOOT PROGRAM</b></td><td><code>$BD16</code></td><td><code>HL</code> = Entry address</td><td>Disables firmware &amp; boots direct machine code.</td></tr>
</table>
