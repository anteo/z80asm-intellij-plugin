package com.z80asm.plugin.documentation

object Z80DocumentationLookup {

    fun getHtmlDocumentation(symbol: String, preferredPlatform: String? = null): String? {
        val trimmed = symbol.trim()
        if (trimmed.isEmpty()) return null

        // 1. Check Instructions
        Z80InstructionDocs.getHtmlDocumentation(trimmed)?.let { return it }

        // 2. Check Directives
        Z80DirectiveDocs.getHtmlDocumentation(trimmed)?.let { return it }

        // 3. Check Registers
        Z80RegisterDocs.getHtmlDocumentation(trimmed)?.let { return it }

        // 4. Check Condition Codes
        Z80ConditionCodeDocs.getHtmlDocumentation(trimmed)?.let { return it }

        // 5. Check Platform Docs
        Z80PlatformDocsRegistry.findTopic(trimmed, preferredPlatform)?.let { (_, topic) ->
            return topic.htmlContent
        }

        return null
    }

    fun getOneLineSummary(symbol: String, preferredPlatform: String? = null): String? {
        val trimmed = symbol.trim()
        if (trimmed.isEmpty()) return null

        Z80InstructionDocs.getOneLineSummary(trimmed)?.let { return it }
        Z80DirectiveDocs.getOneLineSummary(trimmed)?.let { return it }
        Z80RegisterDocs.getOneLineSummary(trimmed)?.let { return it }
        Z80ConditionCodeDocs.getOneLineSummary(trimmed)?.let { return it }

        Z80PlatformDocsRegistry.findTopic(trimmed, preferredPlatform)?.let { (plat, topic) ->
            return if (topic.summary.isNotEmpty()) {
                "[${plat.name}] ${topic.title} - ${topic.summary}"
            } else {
                "[${plat.name}] ${topic.title}"
            }
        }

        return null
    }

    fun isRecognizedSymbol(symbol: String, preferredPlatform: String? = null): Boolean {
        val trimmed = symbol.trim()
        if (trimmed.isEmpty()) return false

        return Z80InstructionDocs.hasInstruction(trimmed) ||
               Z80DirectiveDocs.hasDirective(trimmed) ||
               Z80RegisterDocs.hasRegister(trimmed) ||
               Z80ConditionCodeDocs.hasConditionCode(trimmed) ||
               Z80PlatformDocsRegistry.findTopic(trimmed, preferredPlatform) != null
    }

    fun getAllSymbols(platformId: String? = null): List<String> {
        val list = mutableListOf<String>()
        if (platformId == null || platformId.equals("all", ignoreCase = true) || platformId.equals("core", ignoreCase = true)) {
            list.addAll(Z80InstructionDocs.getAllMnemonics())
            list.addAll(Z80DirectiveDocs.getAllDirectives().map { if (it.startsWith(".")) it else ".$it" })
            list.addAll(Z80RegisterDocs.getAllRegisters())
            list.addAll(Z80ConditionCodeDocs.getAllConditionCodes())
        }

        if (platformId == null || !platformId.equals("core", ignoreCase = true)) {
            list.addAll(Z80PlatformDocsRegistry.getAllPlatformSymbols(platformId))
        }

        return list.distinct()
    }

    fun getWelcomeHtml(targetPlatform: String? = null): String {
        val platform = Z80PlatformDocsRegistry.getPlatform(targetPlatform)
        if (platform != null) {
            return Z80PlatformDocsRegistry.getPlatformLandingHtml(platform)
        }

        return """
            <html>
            <body style='font-family: sans-serif; padding: 10px;'>
                <h2>Z80 Documentation &amp; Platform Reference</h2>
                <p>Welcome to the <b>Z80 Assembly &amp; Platform Reference</b> viewer.</p>
                <p>Select a <b>Platform</b> and <b>Category</b> from the toolbar above, search for any symbol, or move your caret in any Z80 assembly source file.</p>
                
                <h3>Core Z80 Categories:</h3>
                <ul>
                    <li><b>Popular Instructions:</b> 
                        <a href='sym:LD'>LD</a>, 
                        <a href='sym:CP'>CP</a>, 
                        <a href='sym:JR'>JR</a>, 
                        <a href='sym:JP'>JP</a>, 
                        <a href='sym:CALL'>CALL</a>, 
                        <a href='sym:RET'>RET</a>, 
                        <a href='sym:DJNZ'>DJNZ</a>, 
                        <a href='sym:LDIR'>LDIR</a>, 
                        <a href='sym:EX'>EX</a>, 
                        <a href='sym:PUSH'>PUSH</a>, 
                        <a href='sym:POP'>POP</a>
                    </li>
                    <li><b>Directives:</b> 
                        <a href='sym:.org'>.org</a>, 
                        <a href='sym:.db'>.db</a>, 
                        <a href='sym:.dw'>.dw</a>, 
                        <a href='sym:.ds'>.ds</a>, 
                        <a href='sym:.equ'>.equ</a>, 
                        <a href='sym:.align'>.align</a>
                    </li>
                    <li><b>Registers:</b> 
                        <a href='sym:A'>A</a>, 
                        <a href='sym:HL'>HL</a>, 
                        <a href='sym:BC'>BC</a>, 
                        <a href='sym:DE'>DE</a>, 
                        <a href='sym:IX'>IX</a>, 
                        <a href='sym:IY'>IY</a>, 
                        <a href='sym:SP'>SP</a>, 
                        <a href='sym:AF&#39;'>AF'</a>
                    </li>
                    <li><b>Condition Codes:</b> 
                        <a href='sym:NZ'>NZ</a>, 
                        <a href='sym:Z'>Z</a>, 
                        <a href='sym:NC'>NC</a>, 
                        <a href='sym:C'>C</a>
                    </li>
                </ul>

                <h3>Platform Reference Manuals:</h3>
                <ul>
                    <li><a href='plat:msx1'><b>MSX 1</b></a> &mdash; TMS9918A VDP (Registers, Modes), AY-3-8910 PSG, Main ROM BIOS calls (CHPUT, CHGET, LDIRVM), Slot &amp; Memory Maps</li>
                    <li><a href='plat:msx2'><b>MSX 2</b></a> &mdash; Yamaha V9938 VDP (Screen 5-8, Palettes), Hardware Commands (HMMM, LMMM, LINE, PSET), Sub-ROM BIOS</li>
                    <li><a href='plat:zx-spectrum'><b>ZX Spectrum</b></a> &mdash; ULA Screen Memory &amp; Attributes, Port ${'$'}FE, ROM BIOS (PRINT-A, BEEP), System Variables, 128K Paging (${'$'}7FFD)</li>
                    <li><a href='plat:amstrad-cpc'><b>Amstrad CPC</b></a> &mdash; CRTC HD6845 Registers, Gate Array (${'$'}7Fxx, Modes &amp; Inks), Firmware Jump Vectors</li>
                    <li><a href='plat:colecovision'><b>ColecoVision</b></a> &mdash; TMS9918A VDP, SN76489 Sound, Memory &amp; Controller Ports</li>
                </ul>
            </body>
            </html>
        """.trimIndent()
    }
}
