---
id: msx1-bios-chput
title: CHPUT ($00A2) - Character Output
summary: Outputs a character in register A to current screen position.
aliases: CHPUT, 00A2H, $00A2, 00A2
banner: "<b>CHPUT ($00A2)</b> - Main ROM BIOS"
---

Displays the ASCII character in register `A` at the current text cursor position and advances the cursor.

### Parameters

- **Input:** `A` = ASCII code of character to display (e.g. `'A'`, `13` for CR, `10` for LF).
- **Output:** None.
- **Registers Destroyed:** None (all registers preserved).

### Example

<pre><code>    ld hl, message
print_loop:
    ld a, (hl)
    or a                ; End of null-terminated string?
    ret z
    call $00A2        ; CHPUT
    inc hl
    jr print_loop

message:
    .db "Hello, MSX World!", 13, 10, 0</code></pre>
