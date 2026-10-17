package com.z80asm.plugin.documentation

object ZXSpectrumPlatformDocs {

    val PLATFORM: PlatformDefinition by lazy {
        PlatformDefinition(
            id = "zx-spectrum",
            name = "ZX Spectrum",
            description = "Sinclair ZX Spectrum 16K/48K/128K (ULA Video, Port \$FE, ROM Routines, 128K Memory Paging).",
            categories = listOf(
                createUlaCategory(),
                createRomCategory(),
                createSysVarsCategory(),
                create128kCategory()
            )
        )
    }

    private fun createUlaCategory(): PlatformDocCategory {
        val topics = listOf(
            PlatformDocTopic(
                id = "zx-screen-memory",
                title = "Screen Memory Layout (\$4000 - \$5AFF)",
                summary = "ZX Spectrum screen layout: \$4000-\$57FF pixel bitmap (interleaved scanlines) and \$5800-\$5AFF attribute map.",
                aliases = listOf("ZX_SCREEN", "ZX_DISPLAY", "ATTRIBUTES", "ATTRS", "SCREEN_RAM"),
                htmlContent = """
                    <div class='definition'><pre><b>ZX Spectrum Screen Memory Architecture</b> (<code>${'$'}4000 - ${'$'}5AFF</code>, 6912 Bytes)</pre></div>
                    <div class='content'>
                    <p>The Sinclair ZX Spectrum display consists of a 256&times;192 pixel monochrome bitmap interleaved in memory, accompanied by a 32&times;24 character attribute table controlling color:</p>

                    <h4>Memory Allocation</h4>
                    <ul>
                        <li><b>Pixel Bitmap Area:</b> <code>${'$'}4000 - ${'$'}57FF</code> (6144 bytes). Organised in 3 thirds of 64 scanlines each. Inside each third, scanlines are interleaved in 8-line character cell steps:
                            <br><code>Address format: 010T TRRR SSS CCCCC</code> where <code>TT</code>=third (0-2), <code>SSS</code>=character row within third (0-7), <code>RRR</code>=scanline within character (0-7), <code>CCCCC</code>=character column (0-31).</li>
                        <li><b>Attribute Map Area:</b> <code>${'$'}5800 - ${'$'}5AFF</code> (768 bytes). Linear 32&times;24 grid (1 byte per 8&times;8 pixel cell).</li>
                    </ul>

                    <h4>Attribute Byte Bit Layout</h4>
                    <table>
                        <tr><th>Bit 7</th><th>Bit 6</th><th>Bits 5-3</th><th>Bits 2-0</th></tr>
                        <tr align='center'><td>FLASH</td><td>BRIGHT</td><td>PAPER (0-7)</td><td>INK (0-7)</td></tr>
                    </table>

                    <ul>
                        <li><b>FLASH (Bit 7):</b> 1 = Swap INK and PAPER colors periodically at ~1.5 Hz.</li>
                        <li><b>BRIGHT (Bit 6):</b> 1 = Use bright/high-intensity palette; 0 = Normal intensity.</li>
                        <li><b>PAPER (Bits 5-3):</b> Background color code (0 = Black, 1 = Blue, 2 = Red, 3 = Magenta, 4 = Green, 5 = Cyan, 6 = Yellow, 7 = White).</li>
                        <li><b>INK (Bits 2-0):</b> Foreground color code (0 to 7).</li>
                    </ul>
                    </div>
                """.trimIndent()
            ),
            PlatformDocTopic(
                id = "zx-port-fe",
                title = "ULA Port \$FE (Border, Beeper & Keyboard)",
                summary = "Port \$FE controls border color, audio speaker, MIC, and reads 8 half-rows of keyboard matrix.",
                aliases = listOf("PORT_FE", "PORT_\$FE", "ULA_FE", "KEYBOARD_FE", "BORDER"),
                htmlContent = """
                    <div class='definition'><pre><b>ULA Primary I/O Port ${'$'}FE</b> (Read / Write)</pre></div>
                    <div class='content'>
                    <p>The ULA decodes any even I/O address (bit 0 of port = 0), conventionally accessed via <code>${'$'}FE</code>.</p>

                    <h4>Write (Output to Port ${'$'}FE)</h4>
                    <table>
                        <tr><th>Bits 7-5</th><th>Bit 4</th><th>Bit 3</th><th>Bits 2-0</th></tr>
                        <tr align='center'><td>Unused</td><td>EAR / Beeper Out</td><td>MIC Output</td><td>Border Color (0-7)</td></tr>
                    </table>

                    <h4>Read (Keyboard Matrix &amp; Tape Input via Port ${'$'}FE)</h4>
                    <p>To read keyboard half-rows, output the row mask on high address byte (<code>A8 - A15</code>) and read port <code>${'$'}FE</code>:</p>

                    <table>
                        <tr><th>Address High</th><th>Keys (Bits 0 to 4: 0 = Pressed, 1 = Released)</th></tr>
                        <tr><td><code>${'$'}FE (11111110)</code></td><td><b>SHIFT</b> (bit 0), <b>Z</b> (bit 1), <b>X</b> (bit 2), <b>C</b> (bit 3), <b>V</b> (bit 4)</td></tr>
                        <tr><td><code>${'$'}FD (11111101)</code></td><td><b>A</b> (bit 0), <b>S</b> (bit 1), <b>D</b> (bit 2), <b>F</b> (bit 3), <b>G</b> (bit 4)</td></tr>
                        <tr><td><code>${'$'}FB (11111011)</code></td><td><b>Q</b> (bit 0), <b>W</b> (bit 1), <b>E</b> (bit 2), <b>R</b> (bit 3), <b>T</b> (bit 4)</td></tr>
                        <tr><td><code>${'$'}F7 (11110111)</code></td><td><b>1</b> (bit 0), <b>2</b> (bit 1), <b>3</b> (bit 2), <b>4</b> (bit 3), <b>5</b> (bit 4)</td></tr>
                        <tr><td><code>${'$'}EF (11101111)</code></td><td><b>0</b> (bit 0), <b>9</b> (bit 1), <b>8</b> (bit 2), <b>7</b> (bit 3), <b>6</b> (bit 4)</td></tr>
                        <tr><td><code>${'$'}DF (11011111)</code></td><td><b>P</b> (bit 0), <b>O</b> (bit 1), <b>I</b> (bit 2), <b>U</b> (bit 3), <b>Y</b> (bit 4)</td></tr>
                        <tr><td><code>${'$'}BF (10111111)</code></td><td><b>ENTER</b> (bit 0), <b>L</b> (bit 1), <b>K</b> (bit 2), <b>J</b> (bit 3), <b>H</b> (bit 4)</td></tr>
                        <tr><td><code>${'$'}7F (01111111)</code></td><td><b>SPACE</b> (bit 0), <b>SYM</b> (bit 1), <b>M</b> (bit 2), <b>N</b> (bit 3), <b>B</b> (bit 4)</td></tr>
                    </table>
                    </div>
                """.trimIndent()
            )
        )
        return PlatformDocCategory("ULA & Hardware Display", topics)
    }

    private fun createRomCategory(): PlatformDocCategory {
        val topics = listOf(
            PlatformDocTopic(
                id = "zx-rom-print-a",
                title = "PRINT-A (\$0010) - Output Character",
                summary = "Outputs character in A to the currently opened stream / channel.",
                aliases = listOf("PRINT-A", "PRINT_A", "0010H", "\$0010", "0010"),
                htmlContent = """
                    <div class='definition'><pre><b>PRINT-A (${'$'}0010)</b> - Sinclair ZX Spectrum ROM</pre></div>
                    <div class='content'>
                    <p>Outputs the ASCII or Spectrum control character in register <code>A</code> to the active output channel (usually upper screen, channel 2).</p>
                    
                    <h4>Parameters:</h4>
                    <ul>
                        <li><b>Input:</b> <code>A</code> = Character code to print.</li>
                        <li><b>Output:</b> None.</li>
                        <li><b>Registers Destroyed:</b> <code>F</code>.</li>
                    </ul>
                    </div>
                """.trimIndent()
            ),
            PlatformDocTopic(
                id = "zx-rom-beep",
                title = "BEEP (\$03B5) - Tone Generator",
                summary = "Generates tone through beeper with duration in HL and pitch in DE.",
                aliases = listOf("ZX_BEEP", "03B5H", "\$03B5", "03B5"),
                htmlContent = """
                    <div class='definition'><pre><b>BEEP (${'$'}03B5)</b> - Sinclair ZX Spectrum ROM</pre></div>
                    <div class='content'>
                    <p>Plays a sound through the internal speaker/beeper.</p>
                    
                    <h4>Parameters:</h4>
                    <ul>
                        <li><b>Input:</b> <code>HL</code> = Duration (number of cycles / frequency count); <code>DE</code> = Pitch period constant.</li>
                        <li><b>Output:</b> None.</li>
                    </ul>
                    </div>
                """.trimIndent()
            )
        )
        return PlatformDocCategory("ROM BIOS Routines", topics)
    }

    private fun createSysVarsCategory(): PlatformDocCategory {
        val topics = listOf(
            PlatformDocTopic(
                id = "zx-sysvars-overview",
                title = "Key System Variables (\$5C00 - \$5CBF)",
                summary = "ZX Spectrum System Variables: BORDCR (\$5C48), ATTRS (\$5C8D), LAST_K (\$5C08), CHARS (\$5C36), ERR_NR (\$5C3A).",
                aliases = listOf("SYSVARS", "BORDCR", "ATTRS_SYS", "LAST_K", "CHARS_SYS", "ERR_NR"),
                htmlContent = """
                    <div class='definition'><pre><b>ZX Spectrum System Variables</b> (<code>${'$'}5C00 - ${'$'}5CBF</code>)</pre></div>
                    <div class='content'>
                    <table>
                        <tr><th>Address</th><th>Name</th><th>Bytes</th><th>Description</th></tr>
                        <tr><td><code>${'$'}5C08</code></td><td><b>LAST_K</b></td><td>1</td><td>Last key pressed code.</td></tr>
                        <tr><td><code>${'$'}5C36</code></td><td><b>CHARS</b></td><td>2</td><td>Pointer to 256-byte offset below 8x8 font character data in ROM/RAM.</td></tr>
                        <tr><td><code>${'$'}5C3A</code></td><td><b>ERR_NR</b></td><td>1</td><td>Current BASIC error report code minus 1.</td></tr>
                        <tr><td><code>${'$'}5C48</code></td><td><b>BORDCR</b></td><td>1</td><td>Border color multiplied by 8 (used for screen clearing).</td></tr>
                        <tr><td><code>${'$'}5C8D</code></td><td><b>ATTR_P</b></td><td>1</td><td>Permanent screen attribute byte.</td></tr>
                        <tr><td><code>${'$'}5C8E</code></td><td><b>ATTR_T</b></td><td>1</td><td>Temporary screen attribute byte.</td></tr>
                    </table>
                    </div>
                """.trimIndent()
            )
        )
        return PlatformDocCategory("System Variables", topics)
    }

    private fun create128kCategory(): PlatformDocCategory {
        val topics = listOf(
            PlatformDocTopic(
                id = "zx-128-paging",
                title = "ZX Spectrum 128K Memory Paging (Port \$7FFD)",
                summary = "Port \$7FFD manages 128K RAM banking (pages 0-7 at \$C000), ROM 0/1 select, shadow screen, and paging lock.",
                aliases = listOf("PORT_7FFD", "PORT_\$7FFD", "128K_PAGING", "7FFD"),
                htmlContent = """
                    <div class='definition'><pre><b>ZX Spectrum 128K Memory Paging Control</b> (Port <code>${'$'}7FFD</code>)</pre></div>
                    <div class='content'>
                    <p>On the ZX Spectrum 128K / +2 / +3, the upper 16KB memory page (<code>${'$'}C000 - ${'$'}FFFF</code>) can be switched between 8 RAM banks (0 to 7):</p>

                    <table>
                        <tr><th>Bit 5</th><th>Bit 4</th><th>Bit 3</th><th>Bits 2-0</th></tr>
                        <tr align='center'><td>Paging Lock</td><td>ROM Select</td><td>Screen Select</td><td>RAM Bank (0-7) at ${'$'}C000</td></tr>
                    </table>

                    <ul>
                        <li><b>RAM Bank (Bits 2-0):</b> Selects which of RAM banks 0-7 is mapped to <code>${'$'}C000 - ${'$'}FFFF</code>. (Bank 5 is fixed at <code>${'$'}4000</code>, Bank 2 is fixed at <code>${'$'}8000</code>, Bank 0 is standard at <code>${'$'}C000</code>).</li>
                        <li><b>Screen Select (Bit 3):</b> 0 = Normal screen in RAM bank 5 (<code>${'$'}4000</code>); 1 = Shadow screen in RAM bank 7 (<code>${'$'}C000</code>).</li>
                        <li><b>ROM Select (Bit 4):</b> 0 = 128K Editor / Menu ROM (ROM 0); 1 = 48K BASIC Compatibility ROM (ROM 1).</li>
                        <li><b>Paging Lock (Bit 5):</b> 1 = Lock further paging until hardware reset; 0 = Paging enabled.</li>
                    </ul>
                    </div>
                """.trimIndent()
            )
        )
        return PlatformDocCategory("128K Paging & Architecture", topics)
    }
}
