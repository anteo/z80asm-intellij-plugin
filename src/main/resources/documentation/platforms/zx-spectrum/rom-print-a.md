---
id: zx-rom-print-a
title: PRINT-A ($0010) - Output Character
summary: Outputs character in A to the currently opened stream / channel.
aliases: PRINT-A, PRINT_A, 0010H, $0010, 0010
banner: "<b>PRINT-A ($0010)</b> - Sinclair ZX Spectrum ROM"
---

Outputs the ASCII or Spectrum control character in register `A` to the active output channel (usually upper screen, channel 2).

### Parameters

- **Input:** `A` = Character code to print.
- **Output:** None.
- **Registers Destroyed:** `F`.
