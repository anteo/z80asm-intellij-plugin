---
id: msx1-memory-map
title: Memory Map & 64KB Page Architecture
summary: Z80 64KB Address space partitioned into four 16KB Pages (Page 0-3) and Slot selection.
aliases: MEMORY_MAP, SLOT_MAP, PAGE0, PAGE1, PAGE2, PAGE3
banner: "<b>MSX 64KB Memory Architecture</b>"
---

The 64KB address space of the Z80 CPU is divided into four 16KB pages:

<table>
    <tr><th>Page</th><th>Address Range</th><th>Standard Usage</th></tr>
    <tr><td><b>Page 0</b></td><td><code>$0000 - $3FFF</code> (16KB)</td><td><b>Main ROM BIOS &amp; BASIC Interpreter</b> (Slot 0)</td></tr>
    <tr><td><b>Page 1</b></td><td><code>$4000 - $7FFF</code> (16KB)</td><td><b>BASIC Extended ROM / Cartridge ROM 1</b> (Slot 1 or 2)</td></tr>
    <tr><td><b>Page 2</b></td><td><code>$8000 - $BFFF</code> (16KB)</td><td><b>User RAM / 32KB Cartridge ROM</b></td></tr>
    <tr><td><b>Page 3</b></td><td><code>$C000 - $FFFF</code> (16KB)</td><td><b>Main RAM &amp; System Variables</b> (Stack, hooks, BIOS work area at <code>$F380 - $FFFF</code>)</td></tr>
</table>
