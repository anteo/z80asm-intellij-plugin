---
id: msx1-bios-chget
title: CHGET ($009F) - Character Input
summary: Waits for a keypress from keyboard and returns character code in A.
aliases: CHGET, 009FH, $009F, 009F
banner: "<b>CHGET ($009F)</b> - Main ROM BIOS"
---

Waits for a character input from the keyboard buffer. If the buffer is empty, execution halts until a key is pressed.

### Parameters

- **Input:** None.
- **Output:** `A` = ASCII code / key code of pressed key.
- **Registers Destroyed:** `A`.
