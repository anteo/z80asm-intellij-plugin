---
id: zx-sysvars-overview
title: Key System Variables ($5C00 - $5CBF)
summary: ZX Spectrum System Variables: BORDCR ($5C48), ATTRS ($5C8D), LAST_K ($5C08), CHARS ($5C36), ERR_NR ($5C3A).
aliases: SYSVARS, BORDCR, ATTRS_SYS, LAST_K, CHARS_SYS, ERR_NR
banner: "<b>ZX Spectrum System Variables</b> (<code>$5C00 - $5CBF</code>)"
---

<table>
    <tr><th>Address</th><th>Name</th><th>Bytes</th><th>Description</th></tr>
    <tr><td><code>$5C08</code></td><td><b>LAST_K</b></td><td>1</td><td>Last key pressed code.</td></tr>
    <tr><td><code>$5C36</code></td><td><b>CHARS</b></td><td>2</td><td>Pointer to 256-byte offset below 8x8 font character data in ROM/RAM.</td></tr>
    <tr><td><code>$5C3A</code></td><td><b>ERR_NR</b></td><td>1</td><td>Current BASIC error report code minus 1.</td></tr>
    <tr><td><code>$5C48</code></td><td><b>BORDCR</b></td><td>1</td><td>Border color multiplied by 8 (used for screen clearing).</td></tr>
    <tr><td><code>$5C8D</code></td><td><b>ATTR_P</b></td><td>1</td><td>Permanent screen attribute byte.</td></tr>
    <tr><td><code>$5C8E</code></td><td><b>ATTR_T</b></td><td>1</td><td>Temporary screen attribute byte.</td></tr>
</table>
