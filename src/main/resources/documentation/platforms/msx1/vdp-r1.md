---
id: msx1-vdp-r1
title: VDP Register 1 (Mode Control 2 & Interrupts)
summary: VDP Register 1 controls screen blanking, VBlank IRQ, 16K VRAM, sprite size (8x8/16x16) and zoom.
aliases: VDP_R1, VDP_REG1, R1, RG1SAV
banner: "<b>VDP Register 1 (Mode Control 2 &amp; Configuration)</b>"
---

Controls primary display settings. Mirrored at system variable `RG1SAV ($F3E0)`.

<table>
    <tr><th>Bit 7</th><th>Bit 6</th><th>Bit 5</th><th>Bit 4</th><th>Bit 3</th><th>Bit 2</th><th>Bit 1</th><th>Bit 0</th></tr>
    <tr align='center'><td>4/16K</td><td>BL</td><td>GINT</td><td>M1</td><td>M2</td><td>0</td><td>SIZE</td><td>MAG</td></tr>
</table>

- **4/16K (Bit 7):** 1 = 16KB VRAM selection (standard for MSX); 0 = 4KB VRAM.
- **BL (Bit 6):** Blank screen. 1 = Display active; 0 = Screen blanked (border color only). Blanking hides the sprite and pattern planes but the backdrop color still shows through, and no VRAM table is destroyed.
- **GINT (Bit 5):** Frame interrupt (VBlank IRQ) enable. 1 = Generate vertical retrace interrupt (50Hz PAL / 60Hz NTSC); 0 = Disable. The interrupt fires at the end of the last active raster line, just before vertical retrace - the ideal moment to update VRAM for the next frame.
- **M1 (Bit 4):** Screen mode bit 1. Set to 1 for **Screen 0 (Text 40x24)**.
- **M2 (Bit 3):** Screen mode bit 2. Set to 1 for **Screen 3 (Multicolor 64x48)**.
- **(Bit 2):** Reserved. Must be written as 0.
- **SIZE (Bit 1):** Sprite size. 1 = 16x16 pixel sprites (32 bytes per sprite); 0 = 8x8 pixel sprites (8 bytes per sprite).
- **MAG (Bit 0):** Sprite magnification. 1 = 2x zoomed sprites (each pixel displayed as 2x2, so 8x8 becomes 16x16 and 16x16 becomes 32x32); 0 = Normal size.

### Interrupt Handling

The VBlank interrupt is level triggered: the INT line goes low and stays low until the **status register is read**. Read port `$99` exactly once per frame, otherwise no further interrupt is delivered. See *VDP Status Register*.

Conveniently, writing any value to Register 1 also clears the pending interrupt flag, which is a quick way to suppress a stray interrupt.
