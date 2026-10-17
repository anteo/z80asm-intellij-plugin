package com.z80asm.plugin.documentation

object AmstradCPCPlatformDocs {

    val PLATFORM: PlatformDefinition by lazy {
        PlatformDefinition(
            id = "amstrad-cpc",
            name = "Amstrad CPC",
            description = "Amstrad CPC 464/664/6128 (CRTC HD6845, Gate Array, AY-3-8912, Firmware Vectors).",
            categories = listOf(
                createCrtcCategory(),
                createGateArrayCategory(),
                createFirmwareCategory()
            )
        )
    }

    private fun createCrtcCategory(): PlatformDocCategory {
        val topics = listOf(
            PlatformDocTopic(
                id = "cpc-crtc-overview",
                title = "CRTC (HD6845) Video Controller",
                summary = "Hitachi HD6845 / Motorola 6845 CRTC video controller: Ports \$BC00 (select) and \$BD00 (data), Registers R0-R17.",
                aliases = listOf("CRTC", "HD6845", "6845", "CPC_CRTC", "BC00", "BD00"),
                htmlContent = """
                    <div class='definition'><pre><b>Hitachi HD6845 / 6845 CRTC Video Controller</b> (I/O: Select <code>${'$'}BC00</code>, Data <code>${'$'}BD00</code>)</pre></div>
                    <div class='content'>
                    <p>The CRTC generates video display timing, screen geometry, horizontal/vertical sync, and memory refresh addressing for the Amstrad CPC.</p>

                    <h4>CRTC Registers Overview</h4>
                    <table>
                        <tr><th>Reg</th><th>Name</th><th>Standard Value</th><th>Function</th></tr>
                        <tr><td><b>R0</b></td><td>Horizontal Total</td><td>63</td><td>Total characters per scanline minus 1</td></tr>
                        <tr><td><b>R1</b></td><td>Horizontal Displayed</td><td>40</td><td>Visible character columns per scanline</td></tr>
                        <tr><td><b>R2</b></td><td>Horizontal Sync Position</td><td>46</td><td>Horizontal sync pulse position</td></tr>
                        <tr><td><b>R3</b></td><td>Sync Widths</td><td><code>${'$'}8E</code></td><td>Horizontal (bits 0-3) and Vertical (bits 4-7) sync pulse widths</td></tr>
                        <tr><td><b>R4</b></td><td>Vertical Total</td><td>38</td><td>Total character rows per frame minus 1</td></tr>
                        <tr><td><b>R5</b></td><td>Vertical Total Adjust</td><td>0</td><td>Extra raster lines for exact 50Hz timing</td></tr>
                        <tr><td><b>R6</b></td><td>Vertical Displayed</td><td>25</td><td>Visible character rows per frame</td></tr>
                        <tr><td><b>R7</b></td><td>Vertical Sync Position</td><td>30</td><td>Vertical sync pulse row position</td></tr>
                        <tr><td><b>R9</b></td><td>Max Raster Address</td><td>7</td><td>Scanlines per character cell minus 1 (8 lines = 7)</td></tr>
                        <tr><td><b>R12, R13</b></td><td>Screen Start Address</td><td><code>${'$'}30, ${'$'}00</code></td><td>Base VRAM address high/low byte (e.g. <code>${'$'}C000</code> / 4)</td></tr>
                    </table>
                    </div>
                """.trimIndent()
            )
        )
        return PlatformDocCategory("CRTC Video Controller", topics)
    }

    private fun createGateArrayCategory(): PlatformDocCategory {
        val topics = listOf(
            PlatformDocTopic(
                id = "cpc-gate-array",
                title = "CPC Gate Array (\$7Fxx)",
                summary = "Amstrad Gate Array (\$7Fxx): Pen selection, color palette (16 colors from 27), ROM banking, and video modes 0, 1, 2.",
                aliases = listOf("GATE_ARRAY", "CPC_GA", "PALETTE_GA", "MODE0", "MODE1", "MODE2", "7FXX"),
                htmlContent = """
                    <div class='definition'><pre><b>Amstrad CPC Gate Array</b> (I/O Port: <code>${'$'}7Fxx</code>)</pre></div>
                    <div class='content'>
                    <p>The Custom Gate Array handles ink palette assignment, screen video modes, Upper/Lower ROM bank enabling, and generates 300Hz maskable CPU interrupts.</p>

                    <h4>Gate Array Commands (Output byte to <code>${'$'}7Fxx</code>)</h4>
                    <ul>
                        <li><b>Select Pen (Bits 7-6 = 00):</b> <code>000ppppp</code> &mdash; Selects active pen 0-15 (or border = 16) to change its color ink.</li>
                        <li><b>Select Color Ink (Bits 7-6 = 01):</b> <code>010ccccc</code> &mdash; Assigns one of 27 hardware color inks to the currently selected pen.</li>
                        <li><b>Select Mode &amp; ROMs (Bits 7-6 = 10):</b> <code>100LUMMM</code>:
                            <ul>
                                <li><code>MMM</code> = Video Mode (00: Mode 0 160x200 16-color, 01: Mode 1 320x200 4-color, 10: Mode 2 640x200 2-color).</li>
                                <li><code>U</code> = Upper ROM Enable (0 = Enabled at <code>${'$'}C000-${'$'}FFFF</code>; 1 = Disabled).</li>
                                <li><code>L</code> = Lower ROM Enable (0 = OS ROM Enabled at <code>${'$'}0000-${'$'}3FFF</code>; 1 = Disabled).</li>
                            </ul>
                        </li>
                    </ul>
                    </div>
                """.trimIndent()
            )
        )
        return PlatformDocCategory("Gate Array & Graphics", topics)
    }

    private fun createFirmwareCategory(): PlatformDocCategory {
        val topics = listOf(
            PlatformDocTopic(
                id = "cpc-firmware-vectors",
                title = "CPC Firmware Jump Vectors",
                summary = "Essential CPC OS Firmware jump vectors: TXT OUTPUT (\$BB5A), SCR SET MODE (\$BC0E), KM READ CHAR (\$BB09).",
                aliases = listOf("TXT_OUTPUT", "SCR_SET_MODE", "KM_READ_CHAR", "GRA_LINE_ABS", "MC_BOOT_PROGRAM", "\$BB5A", "\$BC0E", "\$BB09"),
                htmlContent = """
                    <div class='definition'><pre><b>Amstrad CPC Firmware Jump Vectors</b> (Low-memory entry points)</pre></div>
                    <div class='content'>
                    <table>
                        <tr><th>Vector</th><th>Address</th><th>Parameters</th><th>Description</th></tr>
                        <tr><td><b>TXT OUTPUT</b></td><td><code>${'$'}BB5A</code></td><td><code>A</code> = Character code</td><td>Outputs character to current text window.</td></tr>
                        <tr><td><b>TXT SET CURSOR</b></td><td><code>${'$'}BB75</code></td><td><code>H</code> = Column, <code>L</code> = Row</td><td>Positions text cursor.</td></tr>
                        <tr><td><b>SCR SET MODE</b></td><td><code>${'$'}BC0E</code></td><td><code>A</code> = Screen Mode (0, 1, 2)</td><td>Changes screen video mode.</td></tr>
                        <tr><td><b>SCR SET BORDER</b></td><td><code>${'$'}BC38</code></td><td><code>B</code> = Ink 1, <code>C</code> = Ink 2</td><td>Sets border color (and flashing inks).</td></tr>
                        <tr><td><b>KM READ CHAR</b></td><td><code>${'$'}BB09</code></td><td>Output: <code>A</code> = Character, Carry set if key pressed</td><td>Reads a character from keyboard stream without blocking.</td></tr>
                        <tr><td><b>KM WAIT CHAR</b></td><td><code>${'$'}BB06</code></td><td>Output: <code>A</code> = Character</td><td>Waits until a key is pressed.</td></tr>
                        <tr><td><b>GRA LINE ABS</b></td><td><code>${'$'}BBF6</code></td><td><code>DE</code> = Target X, <code>HL</code> = Target Y</td><td>Draws line from graphic cursor to (X, Y).</td></tr>
                        <tr><td><b>MC BOOT PROGRAM</b></td><td><code>${'$'}BD16</code></td><td><code>HL</code> = Entry address</td><td>Disables firmware &amp; boots direct machine code.</td></tr>
                    </table>
                    </div>
                """.trimIndent()
            )
        )
        return PlatformDocCategory("Firmware & Jump Vectors", topics)
    }
}
