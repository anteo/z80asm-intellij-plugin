package com.z80asm.plugin.documentation

object MSX1PlatformDocs {

    val PLATFORM: PlatformDefinition by lazy {
        PlatformDefinition(
            id = "msx1",
            name = "MSX 1",
            description = "MSX 1 Home Computer standard (TMS9918A VDP, AY-3-8910 PSG, 8255 PPI, Main ROM BIOS).",
            categories = listOf(
                createVdpCategory(),
                createPsgCategory(),
                createBiosCategory(),
                createIoMemoryCategory()
            )
        )
    }

    private fun createVdpCategory(): PlatformDocCategory {
        val topics = listOf(
            PlatformDocTopic(
                id = "msx1-vdp-overview",
                title = "VDP (TMS9918A) Overview & Ports",
                summary = "TMS9918A Video Display Processor architecture and I/O ports ($98, $99).",
                aliases = listOf("TMS9918A", "TMS9918", "TMS9928", "TMS9929", "VDP", "VDPDR", "VDPSR"),
                htmlContent = """
                    <div class='definition'><pre><b>TMS9918A Video Display Processor</b> (I/O Ports: Data <b>${'$'}98</b>, Control/Status <b>${'$'}99</b>)</pre></div>
                    <div class='content'>
                    <p>The <b>Texas Instruments TMS9918A</b> (or TMS9928A/TMS9929A for PAL) is the video display processor for MSX 1 systems. It connects to 16KB of dedicated VRAM and outputs a 256x192 active display with 32 hardware sprites and 15 fixed colors plus transparent.</p>
                    
                    <h4>I/O Ports</h4>
                    <table>
                        <tr><th>Port</th><th>R/W</th><th>Description</th></tr>
                        <tr><td><code>${'$'}98</code></td><td>Read / Write</td><td><b>VRAM Data Port</b> (read or write bytes to current VRAM address)</td></tr>
                        <tr><td><code>${'$'}99</code></td><td>Write</td><td><b>VDP Control Port</b> (set VRAM read/write address, or write to VDP register 0-7)</td></tr>
                        <tr><td><code>${'$'}99</code></td><td>Read</td><td><b>VDP Status Register</b> (S#0: Frame Interrupt Flag, 5th Sprite Flag, 5th Sprite Number)</td></tr>
                    </table>

                    <h4>Setting VRAM Access Address</h4>
                    <p>To set the 14-bit VRAM address (<code>${'$'}0000 - ${'$'}3FFF</code>):</p>
                    <ul>
                        <li><b>For Reading:</b> Output low address byte to port <code>${'$'}99</code>, then output high address byte with bit 6 and 7 cleared (<code>address & ${'$'}3F</code>) to port <code>${'$'}99</code>.</li>
                        <li><b>For Writing:</b> Output low address byte to port <code>${'$'}99</code>, then output high address byte ORed with <code>${'$'}40</code> (bit 6 set) to port <code>${'$'}99</code>.</li>
                    </ul>

                    <h4>Writing to VDP Registers</h4>
                    <p>Output the register data value to port <code>${'$'}99</code>, then output <code>${'$'}80 | register_number</code> (bit 7 set) to port <code>${'$'}99</code>.</p>
                    <pre><code>; Example: Set VDP Register 7 (Backdrop Color) to Dark Blue (4)
    ld a, 4             ; Value: Text color = black, Border = dark blue
    out (${'$'}99), a
    ld a, ${'$'}80 | 7       ; Register 7 command
    out (${'$'}99), a</code></pre>
                    </div>
                """.trimIndent()
            ),
            PlatformDocTopic(
                id = "msx1-vdp-r0",
                title = "VDP Register 0 (Mode Control 1)",
                summary = "VDP Register 0 controls screen mode bit M3 and external video synchronization.",
                aliases = listOf("VDP_R0", "VDP_REG0", "R0", "RG0SAV"),
                htmlContent = """
                    <div class='definition'><pre><b>VDP Register 0 (Mode Control 1)</b></pre></div>
                    <div class='content'>
                    <p>Controls screen mode bit M3 and external video synchronization. Default value in BIOS is stored at system variable <code>RG0SAV (${'$'}F3DF)</code>.</p>
                    
                    <table>
                        <tr><th>Bit 7</th><th>Bit 6</th><th>Bit 5</th><th>Bit 4</th><th>Bit 3</th><th>Bit 2</th><th>Bit 1</th><th>Bit 0</th></tr>
                        <tr align='center'><td>0</td><td>0</td><td>0</td><td>0</td><td>0</td><td>0</td><td>M3</td><td>EXTVID</td></tr>
                    </table>

                    <ul>
                        <li><b>M3 (Bit 1):</b> Mode bit 3. Set to 1 for <b>Screen 2 (Graphics Mode 2)</b>; 0 for Screen 0, 1, 3.</li>
                        <li><b>EXTVID (Bit 0):</b> External video input sync. Set to 1 to sync VDP to external video; 0 for internal sync (standard).</li>
                    </ul>
                    </div>
                """.trimIndent()
            ),
            PlatformDocTopic(
                id = "msx1-vdp-r1",
                title = "VDP Register 1 (Mode Control 2 & Interrupts)",
                summary = "VDP Register 1 controls screen blanking, VBlank IRQ, 16K VRAM, sprite size (8x8/16x16) and zoom.",
                aliases = listOf("VDP_R1", "VDP_REG1", "R1", "RG1SAV"),
                htmlContent = """
                    <div class='definition'><pre><b>VDP Register 1 (Mode Control 2 &amp; Configuration)</b></pre></div>
                    <div class='content'>
                    <p>Controls primary display settings. Mirrored at system variable <code>RG1SAV (${'$'}F3E0)</code>.</p>
                    
                    <table>
                        <tr><th>Bit 7</th><th>Bit 6</th><th>Bit 5</th><th>Bit 4</th><th>Bit 3</th><th>Bit 2</th><th>Bit 1</th><th>Bit 0</th></tr>
                        <tr align='center'><td>4/16K</td><td>BL</td><td>GINT</td><td>M1</td><td>M2</td><td>0</td><td>SIZE</td><td>MAG</td></tr>
                    </table>

                    <ul>
                        <li><b>4/16K (Bit 7):</b> 1 = 16KB VRAM selection (standard for MSX); 0 = 4KB VRAM.</li>
                        <li><b>BL (Bit 6):</b> Blank screen. 1 = Display active; 0 = Screen blanked (border color only).</li>
                        <li><b>GINT (Bit 5):</b> Frame interrupt (VBlank IRQ) enable. 1 = Generate vertical retrace interrupt (50Hz PAL / 60Hz NTSC); 0 = Disable.</li>
                        <li><b>M1 (Bit 4):</b> Screen mode bit 1. Set to 1 for <b>Screen 0 (Text 40x24)</b>.</li>
                        <li><b>M2 (Bit 3):</b> Screen mode bit 2. Set to 1 for <b>Screen 3 (Multicolor 64x48)</b>.</li>
                        <li><b>SIZE (Bit 1):</b> Sprite size. 1 = 16x16 pixel sprites (32 bytes per sprite); 0 = 8x8 pixel sprites (8 bytes per sprite).</li>
                        <li><b>MAG (Bit 0):</b> Sprite magnification. 1 = 2x zoomed sprites (each pixel displayed as 2x2); 0 = Normal size.</li>
                    </ul>
                    </div>
                """.trimIndent()
            ),
            PlatformDocTopic(
                id = "msx1-vdp-r2-r7",
                title = "VDP Base Address Registers (R2 - R7)",
                summary = "VDP Base Address Registers R2-R6 (Pattern, Color, Sprite tables) and Register 7 (Backdrop Color).",
                aliases = listOf("VDP_R2", "VDP_R3", "VDP_R4", "VDP_R5", "VDP_R6", "VDP_R7", "RG2SAV", "RG7SAV"),
                htmlContent = """
                    <div class='definition'><pre><b>VDP Table Base Address &amp; Color Registers (R2 - R7)</b></pre></div>
                    <div class='content'>
                    <table>
                        <tr><th>Reg</th><th>Name</th><th>Base Multiplier</th><th>Description</th></tr>
                        <tr><td><b>R2</b></td><td>Pattern Name Table Base</td><td><code>value &times; ${'$'}400</code></td><td>Base address of screen layout table (e.g. <code>${'$'}1800</code> for Screen 2).</td></tr>
                        <tr><td><b>R3</b></td><td>Color Table Base</td><td><code>value &times; ${'$'}40</code></td><td>Base address of color attribute table (<code>${'$'}2000</code> in Screen 2: set to <code>${'$'}FF</code>).</td></tr>
                        <tr><td><b>R4</b></td><td>Pattern Generator Base</td><td><code>value &times; ${'$'}800</code></td><td>Base address of character bitmap table (<code>${'$'}0000</code> in Screen 2: set to <code>${'$'}03</code>).</td></tr>
                        <tr><td><b>R5</b></td><td>Sprite Attribute Table Base</td><td><code>value &times; ${'$'}80</code></td><td>Base address of 32-entry sprite attributes (Y, X, pattern, color) (e.g. <code>${'$'}1B00</code>).</td></tr>
                        <tr><td><b>R6</b></td><td>Sprite Generator Base</td><td><code>value &times; ${'$'}800</code></td><td>Base address of sprite pattern bitmaps (e.g. <code>${'$'}3800</code>).</td></tr>
                        <tr><td><b>R7</b></td><td>Text &amp; Backdrop Color</td><td>Bits 7-4: Text, Bits 3-0: Border</td><td>Text color in Screen 0 (upper nibble) and border/backdrop color (lower nibble).</td></tr>
                    </table>

                    <h4>TMS9918A 16-Color Palette:</h4>
                    <p><code>0: Transparent</code>, <code>1: Black</code>, <code>2: Medium Green</code>, <code>3: Light Green</code>, <code>4: Dark Blue</code>, <code>5: Light Blue</code>, <code>6: Dark Red</code>, <code>7: Cyan</code>, <code>8: Medium Red</code>, <code>9: Light Red</code>, <code>10: Dark Yellow</code>, <code>11: Light Yellow</code>, <code>12: Dark Green</code>, <code>13: Magenta</code>, <code>14: Gray</code>, <code>15: White</code>.</p>
                    </div>
                """.trimIndent()
            ),
            PlatformDocTopic(
                id = "msx1-vdp-modes",
                title = "MSX 1 Screen Modes (Screen 0, 1, 2, 3)",
                summary = "TMS9918A Screen Modes: Screen 0 (Text 40), Screen 1 (Text 32), Screen 2 (Graphics 256x192), Screen 3 (Multicolor).",
                aliases = listOf("SCREEN0", "SCREEN1", "SCREEN2", "SCREEN3", "GRAPHICS2", "TEXT40"),
                htmlContent = """
                    <div class='definition'><pre><b>MSX 1 Screen Modes Overview</b></pre></div>
                    <div class='content'>
                    <table>
                        <tr><th>Mode</th><th>VDP Name</th><th>Resolution</th><th>Colors</th><th>Sprites?</th><th>M1, M2, M3</th></tr>
                        <tr><td><b>Screen 0</b></td><td>Text Mode 1</td><td>40 &times; 24 chars (6&times;8 font, 240&times;192 px)</td><td>2 (Foreground / Background)</td><td>No</td><td>M1=1, M2=0, M3=0</td></tr>
                        <tr><td><b>Screen 1</b></td><td>Text Mode 2</td><td>32 &times; 24 chars (8&times;8 font, 256&times;192 px)</td><td>16 (2 colors per 8-char block)</td><td>Yes</td><td>M1=0, M2=0, M3=0</td></tr>
                        <tr><td><b>Screen 2</b></td><td>Graphics Mode 2</td><td>256 &times; 192 pixels (3 zones of 256 chars)</td><td>16 (2 colors per 8x1 pixel row)</td><td>Yes</td><td>M1=0, M2=0, M3=1</td></tr>
                        <tr><td><b>Screen 3</b></td><td>Multicolor Mode</td><td>64 &times; 48 color blocks (4&times;4 px each)</td><td>16 colors per block</td><td>Yes</td><td>M1=0, M2=1, M3=0</td></tr>
                    </table>

                    <h4>Screen 2 VRAM Memory Layout (Standard Setup)</h4>
                    <ul>
                        <li><b>Pattern Generator Table:</b> <code>${'$'}0000 - ${'$'}17FF</code> (6144 bytes: 3 sets of 256 8x8 character tiles for Top, Middle, Bottom thirds).</li>
                        <li><b>Pattern Name Table:</b> <code>${'$'}1800 - ${'$'}1AFF</code> (768 bytes: 32x24 grid indexed 0..255 per third).</li>
                        <li><b>Sprite Attribute Table:</b> <code>${'$'}1B00 - ${'$'}1B7F</code> (128 bytes: 32 entries &times; 4 bytes: Y, X, Pattern, Color).</li>
                        <li><b>Color Table:</b> <code>${'$'}2000 - ${'$'}37FF</code> (6144 bytes: 3 sets of 256 color bytes defining Foreground/Background nibble per 8-pixel scanline).</li>
                        <li><b>Sprite Generator Table:</b> <code>${'$'}3800 - ${'$'}3FFF</code> (2048 bytes: up to 64 16x16 or 256 8x8 sprite shapes).</li>
                    </ul>
                    </div>
                """.trimIndent()
            )
        )
        return PlatformDocCategory("VDP (TMS9918A)", topics)
    }

    private fun createPsgCategory(): PlatformDocCategory {
        val topics = listOf(
            PlatformDocTopic(
                id = "msx1-psg-overview",
                title = "PSG (AY-3-8910) Sound & I/O Overview",
                summary = "AY-3-8910 Programmable Sound Generator registers and I/O ports (\$A0, \$A1, \$A2).",
                aliases = listOf("AY-3-8910", "YM2149", "PSG", "AY38910", "PSG_REG", "SOUND"),
                htmlContent = """
                    <div class='definition'><pre><b>General Instrument AY-3-8910 / Yamaha YM2149 PSG</b> (I/O Ports: <b>${'$'}A0</b>, <b>${'$'}A1</b>, <b>${'$'}A2</b>)</pre></div>
                    <div class='content'>
                    <p>The <b>AY-3-8910</b> provides 3 independent square-wave tone channels (A, B, C), a white noise generator, an envelope generator with 8 selectable wave patterns, and two 8-bit parallel I/O ports (used for joysticks, keyboard, and cassette).</p>
                    
                    <h4>I/O Ports</h4>
                    <table>
                        <tr><th>Port</th><th>R/W</th><th>Description</th></tr>
                        <tr><td><code>${'$'}A0</code></td><td>Write</td><td><b>PSG Register Latch</b> (Select register 0 to 15)</td></tr>
                        <tr><td><code>${'$'}A1</code></td><td>Write</td><td><b>PSG Write Data</b> (Write value to currently selected register)</td></tr>
                        <tr><td><code>${'$'}A2</code></td><td>Read</td><td><b>PSG Read Data</b> (Read value from currently selected register)</td></tr>
                    </table>

                    <h4>PSG Registers Map</h4>
                    <table>
                        <tr><th>Reg</th><th>Description</th><th>Range / Bits</th></tr>
                        <tr><td><b>R0, R1</b></td><td>Channel A Pitch (Fine / Coarse)</td><td>12-bit period (R0 = 8 bits, R1 = 4 bits)</td></tr>
                        <tr><td><b>R2, R3</b></td><td>Channel B Pitch (Fine / Coarse)</td><td>12-bit period (R2 = 8 bits, R3 = 4 bits)</td></tr>
                        <tr><td><b>R4, R5</b></td><td>Channel C Pitch (Fine / Coarse)</td><td>12-bit period (R4 = 8 bits, R5 = 4 bits)</td></tr>
                        <tr><td><b>R6</b></td><td>Noise Period</td><td>5-bit noise frequency divider (0-31)</td></tr>
                        <tr><td><b>R7</b></td><td>Mixer / Output Control</td><td>Tone &amp; Noise enable flags for Ch A, B, C; I/O Port directions</td></tr>
                        <tr><td><b>R8, R9, R10</b></td><td>Channel A, B, C Amplitude</td><td>Bits 3-0: Fixed volume (0-15); Bit 4: 1 = Use Envelope generator</td></tr>
                        <tr><td><b>R11, R12</b></td><td>Envelope Period (Fine / Coarse)</td><td>16-bit envelope frequency (R11 = low 8 bits, R12 = high 8 bits)</td></tr>
                        <tr><td><b>R13</b></td><td>Envelope Shape / Cycle</td><td>Bits 3-0: Waveform pattern (Attack, Decay, Sustain, Repeat)</td></tr>
                        <tr><td><b>R14, R15</b></td><td>I/O Port A, Port B Data</td><td>Joystick triggers/directions, Kana LED, Keyboard matrix</td></tr>
                    </table>

                    <h4>Writing to a PSG Register in Assembly</h4>
                    <pre><code>; Set Channel A Pitch and Volume
    ld a, 0             ; Register 0 (Channel A Tone Fine)
    out (${'$'}A0), a
    ld a, 100           ; Frequency divider low byte
    out (${'$'}A1), a

    ld a, 8             ; Register 8 (Channel A Amplitude)
    out (${'$'}A0), a
    ld a, 15            ; Maximum volume (15)
    out (${'$'}A1), a</code></pre>
                    </div>
                """.trimIndent()
            ),
            PlatformDocTopic(
                id = "msx1-psg-mixer",
                title = "PSG Register 7 (Mixer / I/O Control)",
                summary = "Mixer register enables/disables tone and noise for channels A, B, C (0 = enabled, 1 = disabled).",
                aliases = listOf("PSG_R7", "PSG_MIXER", "R7_MIXER"),
                htmlContent = """
                    <div class='definition'><pre><b>PSG Register 7 (Mixer / Channel Enable Control)</b></pre></div>
                    <div class='content'>
                    <p>Controls whether tone and/or noise are routed to channels A, B, and C. <b>Note:</b> Active LOW (0 = Enabled, 1 = Disabled / Muted).</p>
                    
                    <table>
                        <tr><th>Bit 7</th><th>Bit 6</th><th>Bit 5</th><th>Bit 4</th><th>Bit 3</th><th>Bit 2</th><th>Bit 1</th><th>Bit 0</th></tr>
                        <tr align='center'><td>Port B Dir</td><td>Port A Dir</td><td>Noise C</td><td>Noise B</td><td>Noise A</td><td>Tone C</td><td>Tone B</td><td>Tone A</td></tr>
                    </table>

                    <ul>
                        <li><b>Tone A / B / C (Bits 0, 1, 2):</b> <code>0</code> = Tone enabled on channel; <code>1</code> = Tone disabled.</li>
                        <li><b>Noise A / B / C (Bits 3, 4, 5):</b> <code>0</code> = Noise enabled on channel; <code>1</code> = Noise disabled.</li>
                        <li><b>Port A / B Direction (Bits 6, 7):</b> <code>0</code> = Input mode (standard for MSX joysticks); <code>1</code> = Output mode.</li>
                    </ul>

                    <p><b>Standard MSX Default:</b> <code>10111000b (${'$'}B8)</code> &mdash; Tone enabled on Ch A, B, C; Noise disabled; Port A input, Port B output.</p>
                    </div>
                """.trimIndent()
            )
        )
        return PlatformDocCategory("PSG (AY-3-8910)", topics)
    }

    private fun createBiosCategory(): PlatformDocCategory {
        val topics = listOf(
            PlatformDocTopic(
                id = "msx1-bios-chput",
                title = "CHPUT ($00A2) - Character Output",
                summary = "Outputs a character in register A to current screen position.",
                aliases = listOf("CHPUT", "00A2H", "$00A2", "00A2"),
                htmlContent = """
                    <div class='definition'><pre><b>CHPUT (${'$'}00A2)</b> - Main ROM BIOS</pre></div>
                    <div class='content'>
                    <p>Displays the ASCII character in register <code>A</code> at the current text cursor position and advances the cursor.</p>
                    
                    <h4>Parameters:</h4>
                    <ul>
                        <li><b>Input:</b> <code>A</code> = ASCII code of character to display (e.g. <code>'A'</code>, <code>13</code> for CR, <code>10</code> for LF).</li>
                        <li><b>Output:</b> None.</li>
                        <li><b>Registers Destroyed:</b> None (all registers preserved).</li>
                    </ul>

                    <h4>Example:</h4>
                    <pre><code>    ld hl, message
print_loop:
    ld a, (hl)
    or a                ; End of null-terminated string?
    ret z
    call ${'$'}00A2        ; CHPUT
    inc hl
    jr print_loop

message:
    .db "Hello, MSX World!", 13, 10, 0</code></pre>
                    </div>
                """.trimIndent()
            ),
            PlatformDocTopic(
                id = "msx1-bios-chget",
                title = "CHGET ($009F) - Character Input",
                summary = "Waits for a keypress from keyboard and returns character code in A.",
                aliases = listOf("CHGET", "009FH", "$009F", "009F"),
                htmlContent = """
                    <div class='definition'><pre><b>CHGET (${'$'}009F)</b> - Main ROM BIOS</pre></div>
                    <div class='content'>
                    <p>Waits for a character input from the keyboard buffer. If the buffer is empty, execution halts until a key is pressed.</p>
                    
                    <h4>Parameters:</h4>
                    <ul>
                        <li><b>Input:</b> None.</li>
                        <li><b>Output:</b> <code>A</code> = ASCII code / key code of pressed key.</li>
                        <li><b>Registers Destroyed:</b> <code>A</code>.</li>
                    </ul>
                    </div>
                """.trimIndent()
            ),
            PlatformDocTopic(
                id = "msx1-bios-screen-routines",
                title = "Screen Mode Initialization BIOS Routines",
                summary = "INITXT ($006C), INIT32 ($006F), INIGRP ($0072), INIMLT ($0075) initialize screen modes 0, 1, 2, 3.",
                aliases = listOf("INITXT", "INIT32", "INIGRP", "INIMLT", "$006C", "$006F", "$0072", "$0075"),
                htmlContent = """
                    <div class='definition'><pre><b>MSX Screen Initialization BIOS Calls</b></pre></div>
                    <div class='content'>
                    <table>
                        <tr><th>Routine</th><th>Address</th><th>Function</th><th>Screen Mode</th></tr>
                        <tr><td><b>INITXT</b></td><td><code>${'$'}006C</code></td><td>Initializes Text 40x24 mode</td><td>Screen 0</td></tr>
                        <tr><td><b>INIT32</b></td><td><code>${'$'}006F</code></td><td>Initializes Text 32x24 mode with sprites</td><td>Screen 1</td></tr>
                        <tr><td><b>INIGRP</b></td><td><code>${'$'}0072</code></td><td>Initializes Graphics 256x192 bitmap mode</td><td>Screen 2</td></tr>
                        <tr><td><b>INIMLT</b></td><td><code>${'$'}0075</code></td><td>Initializes Multicolor 64x48 block mode</td><td>Screen 3</td></tr>
                        <tr><td><b>DISSCR</b></td><td><code>${'$'}0041</code></td><td>Disables screen display (blanks to border color)</td><td>All</td></tr>
                        <tr><td><b>ENASCR</b></td><td><code>${'$'}0044</code></td><td>Enables screen display</td><td>All</td></tr>
                    </table>
                    </div>
                """.trimIndent()
            ),
            PlatformDocTopic(
                id = "msx1-bios-vram-routines",
                title = "VRAM Block Transfer BIOS Routines",
                summary = "FILVRM ($0056), LDIRVM ($005C), LDIRMV ($0059), WRTVRM ($004D), RDVRM ($0047).",
                aliases = listOf("FILVRM", "LDIRVM", "LDIRMV", "WRTVRM", "RDVRM", "WRTVDP", "VDPRED", "$0056", "$005C", "$0059"),
                htmlContent = """
                    <div class='definition'><pre><b>VRAM Access BIOS Routines</b></pre></div>
                    <div class='content'>
                    <table>
                        <tr><th>Routine</th><th>Address</th><th>Parameters</th><th>Description</th></tr>
                        <tr><td><b>LDIRVM</b></td><td><code>${'$'}005C</code></td><td><code>HL</code> = Source RAM address<br><code>DE</code> = Dest VRAM address<br><code>BC</code> = Length in bytes</td><td>Block transfer from RAM to VRAM.</td></tr>
                        <tr><td><b>LDIRMV</b></td><td><code>${'$'}0059</code></td><td><code>HL</code> = Source VRAM address<br><code>DE</code> = Dest RAM address<br><code>BC</code> = Length in bytes</td><td>Block transfer from VRAM to RAM.</td></tr>
                        <tr><td><b>FILVRM</b></td><td><code>${'$'}0056</code></td><td><code>HL</code> = Dest VRAM address<br><code>BC</code> = Length in bytes<br><code>A</code> = Data byte</td><td>Fills a VRAM memory area with value in A.</td></tr>
                        <tr><td><b>WRTVRM</b></td><td><code>${'$'}004D</code></td><td><code>HL</code> = Dest VRAM address<br><code>A</code> = Data byte</td><td>Writes single byte in A to VRAM.</td></tr>
                        <tr><td><b>RDVRM</b></td><td><code>${'$'}0047</code></td><td><code>HL</code> = Source VRAM address<br>Output: <code>A</code> = Data byte</td><td>Reads single byte from VRAM.</td></tr>
                        <tr><td><b>WRTVDP</b></td><td><code>${'$'}0047</code></td><td><code>B</code> = Data byte<br><code>C</code> = Register number (0-7)</td><td>Writes byte in B to VDP register in C.</td></tr>
                    </table>
                    </div>
                """.trimIndent()
            ),
            PlatformDocTopic(
                id = "msx1-bios-slot-routines",
                title = "Slot Management BIOS Routines (RDSLT, WRSLT, CALSLT, ENASLT)",
                summary = "Inter-slot memory access and execution BIOS calls (RDSLT $000C, WRSLT $0014, CALSLT $001C, ENASLT $0024).",
                aliases = listOf("RDSLT", "WRSLT", "CALSLT", "ENASLT", "$000C", "$0014", "$001C", "$0024"),
                htmlContent = """
                    <div class='definition'><pre><b>Slot Switching &amp; Inter-Slot Execution</b></pre></div>
                    <div class='content'>
                    <p>MSX architecture supports up to 4 primary slots, each capable of being sub-slotted into 4 secondary slots. The Main ROM provides standardized routines to access data and call routines across different slots:</p>

                    <table>
                        <tr><th>Routine</th><th>Address</th><th>Parameters</th><th>Description</th></tr>
                        <tr><td><b>RDSLT</b></td><td><code>${'$'}000C</code></td><td><code>A</code> = Slot ID (exx000ss)<br><code>HL</code> = Memory address<br>Output: <code>A</code> = Data byte</td><td>Reads a byte from any slot without permanently switching the active page.</td></tr>
                        <tr><td><b>WRSLT</b></td><td><code>${'$'}0014</code></td><td><code>A</code> = Slot ID<br><code>HL</code> = Memory address<br><code>E</code> = Data byte to write</td><td>Writes a byte to any slot.</td></tr>
                        <tr><td><b>CALSLT</b></td><td><code>${'$'}001C</code></td><td><code>IY</code> = Slot ID in high byte (<code>IYh</code>)<br><code>IX</code> = Routine address to call</td><td>Calls a subroutine in another slot and safely returns back.</td></tr>
                        <tr><td><b>ENASLT</b></td><td><code>${'$'}0024</code></td><td><code>A</code> = Slot ID<br><code>HL</code> = Address in page to map (bits 14-15 select page 0-3)</td><td>Permanently maps the specified slot into the page containing address HL.</td></tr>
                    </table>
                    </div>
                """.trimIndent()
            ),
            PlatformDocTopic(
                id = "msx1-bios-joystick",
                title = "Joystick & Peripheral BIOS Routines (GTSTCK, GTTRIG, BEEP)",
                summary = "GTSTCK ($00D5) reads directional stick, GTTRIG ($00D8) reads trigger buttons, BEEP ($00C0) generates short alert beep.",
                aliases = listOf("GTSTCK", "GTTRIG", "BEEP", "POSIT", "$00D5", "$00D8", "$00C0", "$00C6"),
                htmlContent = """
                    <div class='definition'><pre><b>Peripherals &amp; Audio BIOS Routines</b></pre></div>
                    <div class='content'>
                    <table>
                        <tr><th>Routine</th><th>Address</th><th>Parameters</th><th>Description</th></tr>
                        <tr><td><b>GTSTCK</b></td><td><code>${'$'}00D5</code></td><td><code>A</code> = ID (0=Cursor keys, 1=Joy 1, 2=Joy 2)<br>Output: <code>A</code> = Direction (0=Neutral, 1=Up, 2=Up-Right, 3=Right, 4=Down-Right, 5=Down, 6=Down-Left, 7=Left, 8=Up-Left)</td><td>Reads joystick/cursor directional status.</td></tr>
                        <tr><td><b>GTTRIG</b></td><td><code>${'$'}00D8</code></td><td><code>A</code> = ID (0=Spacebar, 1=Joy 1 Trig A, 2=Joy 2 Trig A, 3=Joy 1 Trig B, 4=Joy 2 Trig B)<br>Output: <code>A</code> = <code>${'$'}FF</code> (Pressed) or <code>${'$'}00</code> (Released)</td><td>Reads joystick button / spacebar state.</td></tr>
                        <tr><td><b>BEEP</b></td><td><code>${'$'}00C0</code></td><td>None</td><td>Emits standard short alert beep.</td></tr>
                        <tr><td><b>POSIT</b></td><td><code>${'$'}00C6</code></td><td><code>H</code> = X column (1-based)<br><code>L</code> = Y row (1-based)</td><td>Moves text cursor to specified column and row.</td></tr>
                    </table>
                    </div>
                """.trimIndent()
            )
        )
        return PlatformDocCategory("BIOS Routines", topics)
    }

    private fun createIoMemoryCategory(): PlatformDocCategory {
        val topics = listOf(
            PlatformDocTopic(
                id = "msx1-io-ports",
                title = "MSX 1 Primary I/O Port Map",
                summary = "Full I/O port mapping for MSX 1 systems (\$98-\$9B VDP, \$A0-\$A2 PSG, \$A8-\$AB PPI 8255).",
                aliases = listOf("IOPORTS", "PORT_MAP", "PPI", "8255"),
                htmlContent = """
                    <div class='definition'><pre><b>MSX 1 Primary I/O Port Map</b></pre></div>
                    <div class='content'>
                    <table>
                        <tr><th>Port Range</th><th>Device</th><th>Function</th></tr>
                        <tr><td><code>${'$'}98</code></td><td>VDP TMS9918A</td><td>VRAM Data Read / Write</td></tr>
                        <tr><td><code>${'$'}99</code></td><td>VDP TMS9918A</td><td>VDP Command / Register Write; Status Read</td></tr>
                        <tr><td><code>${'$'}9A - ${'$'}9B</code></td><td>MSX 2 VDP / Expansion</td><td>Palette &amp; Indirect registers (MSX 2+)</td></tr>
                        <tr><td><code>${'$'}A0</code></td><td>PSG AY-3-8910</td><td>Register Latch select</td></tr>
                        <tr><td><code>${'$'}A1</code></td><td>PSG AY-3-8910</td><td>PSG Register Data Write</td></tr>
                        <tr><td><code>${'$'}A2</code></td><td>PSG AY-3-8910</td><td>PSG Register Data Read</td></tr>
                        <tr><td><code>${'$'}A8</code></td><td>PPI 8255 Port A</td><td>Primary Slot Select (Bits 1-0: Page 0, 3-2: Page 1, 5-4: Page 2, 7-6: Page 3)</td></tr>
                        <tr><td><code>${'$'}A9</code></td><td>PPI 8255 Port B</td><td>Keyboard Matrix Column Return (Read bits 7-0)</td></tr>
                        <tr><td><code>${'$'}AA</code></td><td>PPI 8255 Port C</td><td>Keyboard Row Select (Bits 3-0), Cassette Motor (Bit 4), Audio Out (Bit 5), CAPS LED (Bit 6)</td></tr>
                        <tr><td><code>${'$'}AB</code></td><td>PPI 8255 Control</td><td>PPI Mode Control Register</td></tr>
                    </table>
                    </div>
                """.trimIndent()
            ),
            PlatformDocTopic(
                id = "msx1-memory-map",
                title = "Memory Map & 64KB Page Architecture",
                summary = "Z80 64KB Address space partitioned into four 16KB Pages (Page 0-3) and Slot selection.",
                aliases = listOf("MEMORY_MAP", "SLOT_MAP", "PAGE0", "PAGE1", "PAGE2", "PAGE3"),
                htmlContent = """
                    <div class='definition'><pre><b>MSX 64KB Memory Architecture</b></pre></div>
                    <div class='content'>
                    <p>The 64KB address space of the Z80 CPU is divided into four 16KB pages:</p>
                    
                    <table>
                        <tr><th>Page</th><th>Address Range</th><th>Standard Usage</th></tr>
                        <tr><td><b>Page 0</b></td><td><code>${'$'}0000 - ${'$'}3FFF</code> (16KB)</td><td><b>Main ROM BIOS &amp; BASIC Interpreter</b> (Slot 0)</td></tr>
                        <tr><td><b>Page 1</b></td><td><code>${'$'}4000 - ${'$'}7FFF</code> (16KB)</td><td><b>BASIC Extended ROM / Cartridge ROM 1</b> (Slot 1 or 2)</td></tr>
                        <tr><td><b>Page 2</b></td><td><code>${'$'}8000 - ${'$'}BFFF</code> (16KB)</td><td><b>User RAM / 32KB Cartridge ROM</b></td></tr>
                        <tr><td><b>Page 3</b></td><td><code>${'$'}C000 - ${'$'}FFFF</code> (16KB)</td><td><b>Main RAM &amp; System Variables</b> (Stack, hooks, BIOS work area at <code>${'$'}F380 - ${'$'}FFFF</code>)</td></tr>
                    </table>
                    </div>
                """.trimIndent()
            )
        )
        return PlatformDocCategory("I/O Ports & Memory Map", topics)
    }
}
