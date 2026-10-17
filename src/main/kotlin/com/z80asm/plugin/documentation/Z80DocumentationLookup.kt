package com.z80asm.plugin.documentation

object Z80DocumentationLookup {

    fun getHtmlDocumentation(symbol: String): String? {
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

        return null
    }

    fun getOneLineSummary(symbol: String): String? {
        val trimmed = symbol.trim()
        if (trimmed.isEmpty()) return null

        Z80InstructionDocs.getOneLineSummary(trimmed)?.let { return it }
        Z80DirectiveDocs.getOneLineSummary(trimmed)?.let { return it }
        Z80RegisterDocs.getOneLineSummary(trimmed)?.let { return it }
        Z80ConditionCodeDocs.getOneLineSummary(trimmed)?.let { return it }

        return null
    }

    fun isRecognizedSymbol(symbol: String): Boolean {
        val trimmed = symbol.trim()
        if (trimmed.isEmpty()) return false

        return Z80InstructionDocs.hasInstruction(trimmed) ||
               Z80DirectiveDocs.hasDirective(trimmed) ||
               Z80RegisterDocs.hasRegister(trimmed) ||
               Z80ConditionCodeDocs.hasConditionCode(trimmed)
    }

    fun getAllSymbols(): List<String> {
        val list = mutableListOf<String>()
        list.addAll(Z80InstructionDocs.getAllMnemonics())
        list.addAll(Z80DirectiveDocs.getAllDirectives().map { if (it.startsWith(".")) it else ".$it" })
        list.addAll(Z80RegisterDocs.getAllRegisters())
        list.addAll(Z80ConditionCodeDocs.getAllConditionCodes())
        return list.distinct()
    }

    fun getWelcomeHtml(): String {
        return """
            <html>
            <body style='font-family: sans-serif; padding: 10px;'>
                <h2>Z80 Documentation</h2>
                <p>Welcome to the <b>Z80 Documentation</b> viewer.</p>
                <p>Move your caret over any mnemonic, register, directive, or condition code in a Z80 file, or select a symbol from the search bar above.</p>
                
                <h3>Quick Categories:</h3>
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
            </body>
            </html>
        """.trimIndent()
    }
}
