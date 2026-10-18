---
id: msx1-bios-vram-routines
title: VRAM Block Transfer BIOS Routines
summary: FILVRM ($0056), LDIRVM ($005C), LDIRMV ($0059), WRTVRM ($004D), RDVRM ($0047).
aliases: FILVRM, LDIRVM, LDIRMV, WRTVRM, RDVRM, WRTVDP, VDPRED, $0056, $005C, $0059
banner: "<b>VRAM Access BIOS Routines</b>"
---

<table>
    <tr><th>Routine</th><th>Address</th><th>Parameters</th><th>Description</th></tr>
    <tr><td><b>LDIRVM</b></td><td><code>$005C</code></td><td><code>HL</code> = Source RAM address<br><code>DE</code> = Dest VRAM address<br><code>BC</code> = Length in bytes</td><td>Block transfer from RAM to VRAM.</td></tr>
    <tr><td><b>LDIRMV</b></td><td><code>$0059</code></td><td><code>HL</code> = Source VRAM address<br><code>DE</code> = Dest RAM address<br><code>BC</code> = Length in bytes</td><td>Block transfer from VRAM to RAM.</td></tr>
    <tr><td><b>FILVRM</b></td><td><code>$0056</code></td><td><code>HL</code> = Dest VRAM address<br><code>BC</code> = Length in bytes<br><code>A</code> = Data byte</td><td>Fills a VRAM memory area with value in A.</td></tr>
    <tr><td><b>WRTVRM</b></td><td><code>$004D</code></td><td><code>HL</code> = Dest VRAM address<br><code>A</code> = Data byte</td><td>Writes single byte in A to VRAM.</td></tr>
    <tr><td><b>RDVRM</b></td><td><code>$0047</code></td><td><code>HL</code> = Source VRAM address<br>Output: <code>A</code> = Data byte</td><td>Reads single byte from VRAM.</td></tr>
    <tr><td><b>WRTVDP</b></td><td><code>$0047</code></td><td><code>B</code> = Data byte<br><code>C</code> = Register number (0-7)</td><td>Writes byte in B to VDP register in C.</td></tr>
</table>
