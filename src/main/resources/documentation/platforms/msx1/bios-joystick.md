---
id: msx1-bios-joystick
title: Joystick & Peripheral BIOS Routines (GTSTCK, GTTRIG, BEEP)
summary: GTSTCK ($00D5) reads directional stick, GTTRIG ($00D8) reads trigger buttons, BEEP ($00C0) generates short alert beep.
aliases: GTSTCK, GTTRIG, BEEP, POSIT, $00D5, $00D8, $00C0, $00C6
banner: "<b>Peripherals &amp; Audio BIOS Routines</b>"
---

<table>
    <tr><th>Routine</th><th>Address</th><th>Parameters</th><th>Description</th></tr>
    <tr><td><b>GTSTCK</b></td><td><code>$00D5</code></td><td><code>A</code> = ID (0=Cursor keys, 1=Joy 1, 2=Joy 2)<br>Output: <code>A</code> = Direction (0=Neutral, 1=Up, 2=Up-Right, 3=Right, 4=Down-Right, 5=Down, 6=Down-Left, 7=Left, 8=Up-Left)</td><td>Reads joystick/cursor directional status.</td></tr>
    <tr><td><b>GTTRIG</b></td><td><code>$00D8</code></td><td><code>A</code> = ID (0=Spacebar, 1=Joy 1 Trig A, 2=Joy 2 Trig A, 3=Joy 1 Trig B, 4=Joy 2 Trig B)<br>Output: <code>A</code> = <code>$FF</code> (Pressed) or <code>$00</code> (Released)</td><td>Reads joystick button / spacebar state.</td></tr>
    <tr><td><b>BEEP</b></td><td><code>$00C0</code></td><td>None</td><td>Emits standard short alert beep.</td></tr>
    <tr><td><b>POSIT</b></td><td><code>$00C6</code></td><td><code>H</code> = X column (1-based)<br><code>L</code> = Y row (1-based)</td><td>Moves text cursor to specified column and row.</td></tr>
</table>
