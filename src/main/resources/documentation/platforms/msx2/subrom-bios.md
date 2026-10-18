---
id: msx2-subrom-bios
title: MSX 2 Sub-ROM & Extended BIOS Routines
summary: Sub-ROM routines for MSX 2: NVBGET ($0184), NVBPUT ($0187), palette access, and extended slot services.
aliases: SUBROM, EXTBIO, NVBGET, NVBPUT, $0184, $0187
banner: "<b>MSX 2 Sub-ROM &amp; Extended BIOS Services</b>"
---

MSX 2 introduces a secondary 16KB Sub-ROM located at Slot 0-1 or 3-1 containing extended V9938 commands, palette management, and clock chip routines:

<table>
    <tr><th>Routine</th><th>Address</th><th>Description</th></tr>
    <tr><td><b>NVBGET</b></td><td><code>$0184</code></td><td>Read color palette entry from VDP.</td></tr>
    <tr><td><b>NVBPUT</b></td><td><code>$0187</code></td><td>Write RGB color palette entry to VDP.</td></tr>
    <tr><td><b>EXTBIO</b></td><td><code>$FFCA</code></td><td>Extended BIOS call hook (MSX-DOS2, Kanji ROM, memory mapper).</td></tr>
</table>
