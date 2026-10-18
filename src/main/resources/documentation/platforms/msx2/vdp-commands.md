---
id: msx2-vdp-commands
title: VDP Hardware Drawing Commands
summary: V9938 VDP Command Engine: HMMC, LMMC, HMMM, LMMM, HMMV, LMMV, LINE, PSET, POINT.
aliases: HMMC, LMMC, HMMM, LMMM, HMMV, LMMV, LINE, PSET, POINT, VDP_CMD
banner: "<b>V9938 Hardware Drawing &amp; Blitting Commands</b> (Registers R#32 - R#46)"
---

The V9938 includes a built-in hardware blitter for high-speed block transfers, line drawing, and logical operations (IMP, AND, OR, XOR, NOT):

<table>
    <tr><th>Command</th><th>Opcode</th><th>Parameters</th><th>Function</th></tr>
    <tr><td><b>HMMM</b></td><td><code>$D0</code></td><td>DX, DY, SX, SY, NX, NY</td><td>High-speed Memory-to-Memory Move (VRAM to VRAM rectangular block)</td></tr>
    <tr><td><b>LMMM</b></td><td><code>$90</code></td><td>DX, DY, SX, SY, NX, NY, LOGOP</td><td>Logical Memory-to-Memory Move (with transparency &amp; logical operations)</td></tr>
    <tr><td><b>HMMV</b></td><td><code>$C0</code></td><td>DX, DY, NX, NY, COLOR</td><td>High-speed VRAM Fill with solid color byte</td></tr>
    <tr><td><b>LMMV</b></td><td><code>$80</code></td><td>DX, DY, NX, NY, COLOR, LOGOP</td><td>Logical VRAM Fill with logical operation</td></tr>
    <tr><td><b>HMMC</b></td><td><code>$F0</code></td><td>DX, DY, NX, NY</td><td>High-speed CPU-to-VRAM stream transfer</td></tr>
    <tr><td><b>LMMC</b></td><td><code>$B0</code></td><td>DX, DY, NX, NY, LOGOP</td><td>Logical CPU-to-VRAM stream transfer</td></tr>
    <tr><td><b>LINE</b></td><td><code>$70</code></td><td>DX, DY, MAJ, MIN, COLOR, ARG, LOGOP</td><td>Hardware Bresenham Line Draw</td></tr>
    <tr><td><b>PSET</b></td><td><code>$50</code></td><td>DX, DY, COLOR, LOGOP</td><td>Draw single point</td></tr>
    <tr><td><b>POINT</b></td><td><code>$40</code></td><td>SX, SY</td><td>Read single point color (returns in Status Reg S#7)</td></tr>
</table>
