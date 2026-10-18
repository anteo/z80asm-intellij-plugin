---
id: zx-rom-beep
title: BEEP ($03B5) - Tone Generator
summary: Generates tone through beeper with duration in HL and pitch in DE.
aliases: ZX_BEEP, 03B5H, $03B5, 03B5
banner: "<b>BEEP ($03B5)</b> - Sinclair ZX Spectrum ROM"
---

Plays a sound through the internal speaker/beeper.

### Parameters

- **Input:** `HL` = Duration (number of cycles / frequency count); `DE` = Pitch period constant.
- **Output:** None.
