package com.z80asm.plugin.documentation

object MSX2PlatformDocs {

    val PLATFORM: PlatformDefinition by lazy {
        PlatformDefinition(
            id = "msx2",
            name = "MSX 2",
            description = "MSX 2 Home Computer standard (Yamaha V9938 VDP, 128KB+ VRAM, Extended BIOS, Sub-ROM).",
            categories = listOf(
                createVdpCategory(),
                createExtendedBiosCategory()
            )
        )
    }

    private fun createVdpCategory(): PlatformDocCategory {
        val topics = listOf(
            PlatformDocTopic(
                id = "msx2-vdp-overview",
                title = "Yamaha V9938 VDP Overview & Registers",
                summary = "V9938 Enhanced VDP: 128KB VRAM, 512-color palette, Screen 5-8 bitmapped graphics, and hardware drawing commands.",
                aliases = listOf("V9938", "MSX2_VDP", "SCREEN5", "SCREEN6", "SCREEN7", "SCREEN8"),
                htmlContent = """
                    <div class='definition'><pre><b>Yamaha V9938 Video Display Processor</b> (MSX 2 VDP)</pre></div>
                    <div class='content'>
                    <p>The <b>Yamaha V9938</b> adds high-resolution bitmap graphics, hardware acceleration commands, customizable RGB palettes (512 total colors), and supports up to 128KB (or 192KB) VRAM.</p>

                    <h4>V9938 I/O Ports</h4>
                    <table>
                        <tr><th>Port</th><th>R/W</th><th>Description</th></tr>
                        <tr><td><code>${'$'}98</code></td><td>R/W</td><td>VRAM Data port</td></tr>
                        <tr><td><code>${'$'}99</code></td><td>W</td><td>VDP Register &amp; Command port</td></tr>
                        <tr><td><code>${'$'}99</code></td><td>R</td><td>Status Registers S#0 - S#9 (selected by R#15)</td></tr>
                        <tr><td><code>${'$'}9A</code></td><td>W</td><td>Color Palette Data Write (2 bytes: 00000RRR, 00000BBB then 00000GGG)</td></tr>
                        <tr><td><code>${'$'}9B</code></td><td>W</td><td>Indirect Register Write (auto-increments register index)</td></tr>
                    </table>

                    <h4>MSX 2 Screen Modes</h4>
                    <table>
                        <tr><th>Mode</th><th>Resolution</th><th>Colors</th><th>Memory / Line</th></tr>
                        <tr><td><b>Screen 5</b></td><td>256 &times; 212 / 192</td><td>16 from 512 palette (4bpp)</td><td>128 bytes/line</td></tr>
                        <tr><td><b>Screen 6</b></td><td>512 &times; 212 / 192</td><td>4 from 512 palette (2bpp)</td><td>128 bytes/line</td></tr>
                        <tr><td><b>Screen 7</b></td><td>512 &times; 212 / 192</td><td>16 from 512 palette (4bpp)</td><td>256 bytes/line</td></tr>
                        <tr><td><b>Screen 8</b></td><td>256 &times; 212 / 192</td><td>256 fixed colors (8bpp: GGG/RRR/BB)</td><td>256 bytes/line</td></tr>
                    </table>
                    </div>
                """.trimIndent()
            ),
            PlatformDocTopic(
                id = "msx2-vdp-commands",
                title = "VDP Hardware Drawing Commands",
                summary = "V9938 VDP Command Engine: HMMC, LMMC, HMMM, LMMM, HMMV, LMMV, LINE, PSET, POINT.",
                aliases = listOf("HMMC", "LMMC", "HMMM", "LMMM", "HMMV", "LMMV", "LINE", "PSET", "POINT", "VDP_CMD"),
                htmlContent = """
                    <div class='definition'><pre><b>V9938 Hardware Drawing &amp; Blitting Commands</b> (Registers R#32 - R#46)</pre></div>
                    <div class='content'>
                    <p>The V9938 includes a built-in hardware blitter for high-speed block transfers, line drawing, and logical operations (IMP, AND, OR, XOR, NOT):</p>

                    <table>
                        <tr><th>Command</th><th>Opcode</th><th>Parameters</th><th>Function</th></tr>
                        <tr><td><b>HMMM</b></td><td><code>${'$'}D0</code></td><td>DX, DY, SX, SY, NX, NY</td><td>High-speed Memory-to-Memory Move (VRAM to VRAM rectangular block)</td></tr>
                        <tr><td><b>LMMM</b></td><td><code>${'$'}90</code></td><td>DX, DY, SX, SY, NX, NY, LOGOP</td><td>Logical Memory-to-Memory Move (with transparency &amp; logical operations)</td></tr>
                        <tr><td><b>HMMV</b></td><td><code>${'$'}C0</code></td><td>DX, DY, NX, NY, COLOR</td><td>High-speed VRAM Fill with solid color byte</td></tr>
                        <tr><td><b>LMMV</b></td><td><code>${'$'}80</code></td><td>DX, DY, NX, NY, COLOR, LOGOP</td><td>Logical VRAM Fill with logical operation</td></tr>
                        <tr><td><b>HMMC</b></td><td><code>${'$'}F0</code></td><td>DX, DY, NX, NY</td><td>High-speed CPU-to-VRAM stream transfer</td></tr>
                        <tr><td><b>LMMC</b></td><td><code>${'$'}B0</code></td><td>DX, DY, NX, NY, LOGOP</td><td>Logical CPU-to-VRAM stream transfer</td></tr>
                        <tr><td><b>LINE</b></td><td><code>${'$'}70</code></td><td>DX, DY, MAJ, MIN, COLOR, ARG, LOGOP</td><td>Hardware Bresenham Line Draw</td></tr>
                        <tr><td><b>PSET</b></td><td><code>${'$'}50</code></td><td>DX, DY, COLOR, LOGOP</td><td>Draw single point</td></tr>
                        <tr><td><b>POINT</b></td><td><code>${'$'}40</code></td><td>SX, SY</td><td>Read single point color (returns in Status Reg S#7)</td></tr>
                    </table>
                    </div>
                """.trimIndent()
            )
        )
        return PlatformDocCategory("V9938 Video Display Processor", topics)
    }

    private fun createExtendedBiosCategory(): PlatformDocCategory {
        val topics = listOf(
            PlatformDocTopic(
                id = "msx2-subrom-bios",
                title = "MSX 2 Sub-ROM & Extended BIOS Routines",
                summary = "Sub-ROM routines for MSX 2: NVBGET ($0184), NVBPUT ($0187), palette access, and extended slot services.",
                aliases = listOf("SUBROM", "EXTBIO", "NVBGET", "NVBPUT", "$0184", "$0187"),
                htmlContent = """
                    <div class='definition'><pre><b>MSX 2 Sub-ROM &amp; Extended BIOS Services</b></pre></div>
                    <div class='content'>
                    <p>MSX 2 introduces a secondary 16KB Sub-ROM located at Slot 0-1 or 3-1 containing extended V9938 commands, palette management, and clock chip routines:</p>

                    <table>
                        <tr><th>Routine</th><th>Address</th><th>Description</th></tr>
                        <tr><td><b>NVBGET</b></td><td><code>${'$'}0184</code></td><td>Read color palette entry from VDP.</td></tr>
                        <tr><td><b>NVBPUT</b></td><td><code>${'$'}0187</code></td><td>Write RGB color palette entry to VDP.</td></tr>
                        <tr><td><b>EXTBIO</b></td><td><code>${'$'}FFCA</code></td><td>Extended BIOS call hook (MSX-DOS2, Kanji ROM, memory mapper).</td></tr>
                    </table>
                    </div>
                """.trimIndent()
            )
        )
        return PlatformDocCategory("Sub-ROM & Extended BIOS", topics)
    }
}
