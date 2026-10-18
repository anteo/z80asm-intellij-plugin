---
id: msx1-bios-slot-routines
title: Slot Management BIOS Routines (RDSLT, WRSLT, CALSLT, ENASLT)
summary: Inter-slot memory access and execution BIOS calls (RDSLT $000C, WRSLT $0014, CALSLT $001C, ENASLT $0024).
aliases: RDSLT, WRSLT, CALSLT, ENASLT, $000C, $0014, $001C, $0024
banner: "<b>Slot Switching &amp; Inter-Slot Execution</b>"
---

MSX architecture supports up to 4 primary slots, each capable of being sub-slotted into 4 secondary slots. The Main ROM provides standardized routines to access data and call routines across different slots:

<table>
    <tr><th>Routine</th><th>Address</th><th>Parameters</th><th>Description</th></tr>
    <tr><td><b>RDSLT</b></td><td><code>$000C</code></td><td><code>A</code> = Slot ID (exx000ss)<br><code>HL</code> = Memory address<br>Output: <code>A</code> = Data byte</td><td>Reads a byte from any slot without permanently switching the active page.</td></tr>
    <tr><td><b>WRSLT</b></td><td><code>$0014</code></td><td><code>A</code> = Slot ID<br><code>HL</code> = Memory address<br><code>E</code> = Data byte to write</td><td>Writes a byte to any slot.</td></tr>
    <tr><td><b>CALSLT</b></td><td><code>$001C</code></td><td><code>IY</code> = Slot ID in high byte (<code>IYh</code>)<br><code>IX</code> = Routine address to call</td><td>Calls a subroutine in another slot and safely returns back.</td></tr>
    <tr><td><b>ENASLT</b></td><td><code>$0024</code></td><td><code>A</code> = Slot ID<br><code>HL</code> = Address in page to map (bits 14-15 select page 0-3)</td><td>Permanently maps the specified slot into the page containing address HL.</td></tr>
</table>
