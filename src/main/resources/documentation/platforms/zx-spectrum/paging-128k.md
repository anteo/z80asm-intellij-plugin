---
id: zx-128-paging
title: ZX Spectrum 128K Memory Paging (Port $7FFD)
summary: Port $7FFD manages 128K RAM banking (pages 0-7 at $C000), ROM 0/1 select, shadow screen, and paging lock.
aliases: PORT_7FFD, PORT_$7FFD, 128K_PAGING, 7FFD
banner: "<b>ZX Spectrum 128K Memory Paging Control</b> (Port <code>$7FFD</code>)"
---

On the ZX Spectrum 128K / +2 / +3, the upper 16KB memory page (`$C000 - $FFFF`) can be switched between 8 RAM banks (0 to 7):

<table>
    <tr><th>Bit 5</th><th>Bit 4</th><th>Bit 3</th><th>Bits 2-0</th></tr>
    <tr align='center'><td>Paging Lock</td><td>ROM Select</td><td>Screen Select</td><td>RAM Bank (0-7) at $C000</td></tr>
</table>

- **RAM Bank (Bits 2-0):** Selects which of RAM banks 0-7 is mapped to `$C000 - $FFFF`. (Bank 5 is fixed at `$4000`, Bank 2 is fixed at `$8000`, Bank 0 is standard at `$C000`).
- **Screen Select (Bit 3):** 0 = Normal screen in RAM bank 5 (`$4000`); 1 = Shadow screen in RAM bank 7 (`$C000`).
- **ROM Select (Bit 4):** 0 = 128K Editor / Menu ROM (ROM 0); 1 = 48K BASIC Compatibility ROM (ROM 1).
- **Paging Lock (Bit 5):** 1 = Lock further paging until hardware reset; 0 = Paging enabled.
