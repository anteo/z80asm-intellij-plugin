package com.z80asm.plugin.completion

import com.intellij.codeInsight.completion.*
import com.intellij.codeInsight.lookup.LookupElement
import com.intellij.codeInsight.lookup.LookupElementBuilder
import com.intellij.patterns.PlatformPatterns
import com.intellij.psi.PsiElement
import com.intellij.util.ProcessingContext
import com.z80asm.plugin.Z80Language
import com.z80asm.plugin.psi.Z80Tokens

class Z80CompletionContributor : CompletionContributor() {

    init {
        extend(
            CompletionType.BASIC,
            PlatformPatterns.psiElement().withLanguage(Z80Language),
            object : CompletionProvider<CompletionParameters>() {
                override fun addCompletions(
                    parameters: CompletionParameters,
                    context: ProcessingContext,
                    result: CompletionResultSet
                ) {
                    val position: PsiElement = parameters.position
                    val elementType = position.node.elementType

                    // Avoid offering keyword autocompletions inside comments and literal strings
                    if (elementType == Z80Tokens.COMMENT ||
                        elementType == Z80Tokens.BLOCK_COMMENT ||
                        elementType == Z80Tokens.STRING ||
                        elementType == Z80Tokens.CHARACTER
                    ) {
                        return
                    }

                    // Add user-defined symbols (labels, macros, constants, data) from current file and include hierarchy
                    val file = parameters.position.containingFile ?: parameters.originalFile
                    if (file != null) {
                        val orderedFiles = com.z80asm.plugin.navigation.Z80SymbolResolver.getIncludeOrderedFiles(file.project, file)
                        val addedNames = mutableSetOf<String>()
                        for (f in orderedFiles) {
                            val defs = com.z80asm.plugin.navigation.Z80SymbolResolver.getAllDefinitionsInFile(f)
                            for (def in defs) {
                                if (addedNames.add(def.name)) {
                                    val builder = LookupElementBuilder.create(def.name)
                                        .withTypeText(def.description ?: def.type.name, true)
                                    result.addElement(builder)
                                }
                            }
                        }

                        // Add platform-specific symbols (e.g. BIOS calls, VDP registers)
                        val targetPlat = com.z80asm.plugin.settings.Z80ProjectSettings.getInstance(file.project).targetPlatform
                        val platformsToInclude = if (targetPlat.isNotEmpty() && !targetPlat.equals("core", ignoreCase = true) && !targetPlat.equals("all", ignoreCase = true)) {
                            listOfNotNull(com.z80asm.plugin.documentation.Z80PlatformDocsRegistry.getPlatform(targetPlat))
                        } else {
                            com.z80asm.plugin.documentation.Z80PlatformDocsRegistry.getAllPlatforms()
                        }

                        for (platform in platformsToInclude) {
                            for (topic in platform.getAllTopics()) {
                                for (alias in topic.aliases) {
                                    if (alias.startsWith("$") || alias.startsWith("0")) continue
                                    if (addedNames.add(alias)) {
                                        val builder = LookupElementBuilder.create(alias)
                                            .withTypeText("[${platform.name}] ${topic.title}", true)
                                        result.addElement(builder)
                                    }
                                }
                            }
                        }
                    }

                    result.addAllElements(ALL_LOOKUP_ELEMENTS)
                }
            }
        )
    }

    private data class Mnemonic(
        val name: String,
        val operands: String = "",
        val description: String = ""
    )

    private data class Directive(
        val name: String,
        val operands: String = "",
        val description: String = ""
    )

    private data class Register(
        val name: String,
        val description: String = ""
    )

    private data class ConditionCode(
        val name: String,
        val description: String = ""
    )

    companion object {
        private val INSTRUCTIONS = listOf(
            Mnemonic("LD", "dst, src", "Load data"),
            Mnemonic("ADD", "A, s / HL, ss / IX, pp / IY, rr", "Add"),
            Mnemonic("ADC", "A, s / HL, ss", "Add with carry"),
            Mnemonic("SUB", "s", "Subtract"),
            Mnemonic("SBC", "A, s / HL, ss", "Subtract with carry"),
            Mnemonic("AND", "s", "Logical AND"),
            Mnemonic("OR", "s", "Logical OR"),
            Mnemonic("XOR", "s", "Logical XOR"),
            Mnemonic("CP", "s", "Compare with accumulator"),
            Mnemonic("INC", "r / ss / (HL) / (IX+d) / (IY+d)", "Increment"),
            Mnemonic("DEC", "r / ss / (HL) / (IX+d) / (IY+d)", "Decrement"),
            Mnemonic("DAA", "", "Decimal adjust accumulator"),
            Mnemonic("CPL", "", "Complement accumulator (1's complement)"),
            Mnemonic("NEG", "", "Negate accumulator (2's complement)"),
            Mnemonic("CCF", "", "Complement carry flag"),
            Mnemonic("SCF", "", "Set carry flag"),
            Mnemonic("NOP", "", "No operation"),
            Mnemonic("HALT", "", "Halt CPU"),
            Mnemonic("STOP", "", "Stop CPU"),
            Mnemonic("DI", "", "Disable interrupts"),
            Mnemonic("EI", "", "Enable interrupts"),
            Mnemonic("IM", "0 / 1 / 2", "Set interrupt mode"),
            Mnemonic("EX", "DE, HL / AF, AF' / (SP), HL / (SP), IX / (SP), IY", "Exchange registers"),
            Mnemonic("EXX", "", "Exchange register pairs (BC, DE, HL with BC', DE', HL')"),
            Mnemonic("PUSH", "qq / IX / IY", "Push onto stack"),
            Mnemonic("POP", "qq / IX / IY", "Pop from stack"),
            Mnemonic("JP", "[cc,] nn / (HL) / (IX) / (IY)", "Jump"),
            Mnemonic("JR", "[cc,] offset", "Relative jump"),
            Mnemonic("CALL", "[cc,] nn", "Call subroutine"),
            Mnemonic("RET", "[cc]", "Return from subroutine"),
            Mnemonic("RETI", "", "Return from interrupt"),
            Mnemonic("RETN", "", "Return from non-maskable interrupt"),
            Mnemonic("RST", "p", "Restart ($00, $08, $10, $18, $20, $28, $30, $38)"),
            Mnemonic("DJNZ", "offset", "Decrement B and Jump if Not Zero"),
            Mnemonic("IN", "A, (n) / r, (C)", "Input from port"),
            Mnemonic("OUT", "(n), A / (C), r", "Output to port"),
            Mnemonic("RLCA", "", "Rotate left circular accumulator"),
            Mnemonic("RRCA", "", "Rotate right circular accumulator"),
            Mnemonic("RLA", "", "Rotate left accumulator through carry"),
            Mnemonic("RRA", "", "Rotate right accumulator through carry"),
            Mnemonic("RLC", "r / (HL) / (IX+d) / (IY+d)", "Rotate left circular"),
            Mnemonic("RRC", "r / (HL) / (IX+d) / (IY+d)", "Rotate right circular"),
            Mnemonic("RL", "r / (HL) / (IX+d) / (IY+d)", "Rotate left through carry"),
            Mnemonic("RR", "r / (HL) / (IX+d) / (IY+d)", "Rotate right through carry"),
            Mnemonic("SLA", "r / (HL) / (IX+d) / (IY+d)", "Shift left arithmetic"),
            Mnemonic("SRA", "r / (HL) / (IX+d) / (IY+d)", "Shift right arithmetic"),
            Mnemonic("SRL", "r / (HL) / (IX+d) / (IY+d)", "Shift right logical"),
            Mnemonic("SLL", "r / (HL) / (IX+d) / (IY+d)", "Shift left logical (undocumented)"),
            Mnemonic("SL1", "r / (HL) / (IX+d) / (IY+d)", "Shift left logical (alias for SLL)"),
            Mnemonic("RLD", "", "Rotate left decimal"),
            Mnemonic("RRD", "", "Rotate right decimal"),
            Mnemonic("BIT", "b, r / (HL) / (IX+d) / (IY+d)", "Test bit"),
            Mnemonic("SET", "b, r / (HL) / (IX+d) / (IY+d)", "Set bit"),
            Mnemonic("RES", "b, r / (HL) / (IX+d) / (IY+d)", "Reset bit"),
            Mnemonic("LDI", "", "Block load with increment"),
            Mnemonic("LDIR", "", "Block load and repeat"),
            Mnemonic("LDD", "", "Block load with decrement"),
            Mnemonic("LDDR", "", "Block load with decrement and repeat"),
            Mnemonic("CPI", "", "Block compare with increment"),
            Mnemonic("CPIR", "", "Block compare and repeat"),
            Mnemonic("CPD", "", "Block compare with decrement"),
            Mnemonic("CPDR", "", "Block compare with decrement and repeat"),
            Mnemonic("INI", "", "Block input with increment"),
            Mnemonic("INIR", "", "Block input and repeat"),
            Mnemonic("IND", "", "Block input with decrement"),
            Mnemonic("INDR", "", "Block input with decrement and repeat"),
            Mnemonic("OUTI", "", "Block output with increment"),
            Mnemonic("OTIR", "", "Block output and repeat"),
            Mnemonic("OUTD", "", "Block output with decrement"),
            Mnemonic("OTDR", "", "Block output with decrement and repeat")
        )

        private val DIRECTIVES = listOf(
            Directive("org", "address", "Set program origin address"),
            Directive(".org", "address", "Set program origin address"),
            Directive("db", "byte, ...", "Define byte(s)"),
            Directive(".db", "byte, ...", "Define byte(s)"),
            Directive("defb", "byte, ...", "Define byte(s)"),
            Directive("dw", "word, ...", "Define 16-bit word(s)"),
            Directive(".dw", "word, ...", "Define 16-bit word(s)"),
            Directive("defw", "word, ...", "Define 16-bit word(s)"),
            Directive("ds", "count [, value]", "Define space / reserve memory"),
            Directive(".ds", "count [, value]", "Define space / reserve memory"),
            Directive("defs", "count [, value]", "Define space / reserve memory"),
            Directive("defm", "\"string\"", "Define message / ASCII string"),
            Directive("defc", "symbol = value", "Define constant"),
            Directive("equ", "value", "Equate symbol to numeric value"),
            Directive("equs", "\"string\"", "Equate symbol to string"),
            Directive("if", "condition", "Conditional assembly start"),
            Directive("ifdef", "symbol", "Assemble if the symbol is defined"),
            Directive("ifndef", "symbol", "Assemble if the symbol is undefined"),
            Directive("elif", "condition", "Conditional branch if no earlier branch matched"),
            Directive("elifdef", "symbol", "Branch if the symbol is defined and no earlier branch matched"),
            Directive("elifndef", "symbol", "Branch if the symbol is undefined and no earlier branch matched"),
            Directive("else", "", "Conditional assembly else branch"),
            Directive("endif", "", "End conditional assembly block"),
            Directive("end", "", "End of assembly source"),
            Directive("macro", "name [params]", "Define macro"),
            Directive("endm", "", "End macro definition"),
            Directive("include", "\"filename\"", "Include source file"),
            Directive("incbin", "\"filename\"", "Include binary file"),
            Directive("assert", "condition", "Assembly assertion"),
            Directive("align", "boundary", "Align code to byte boundary"),
            Directive("space", "count", "Reserve space in bytes"),
            Directive("times", "count instruction", "Repeat instruction"),
            Directive("block", "", "Start local block scope"),
            Directive("endblock", "", "End local block scope"),
            Directive("repeat", "count", "Repeat block"),
            Directive("endrep", "", "End repeat block"),
            Directive("while", "condition", "While loop start"),
            Directive("endwhile", "", "End while loop"),
            Directive("section", "name", "Declare section"),
            Directive(".section", "name", "Declare section"),
            Directive("endsect", "", "End section"),
            Directive("public", "symbol", "Export public symbol"),
            Directive("global", "symbol", "Export global symbol"),
            Directive("export", "symbol", "Export symbol"),
            Directive("import", "symbol", "Import external symbol"),
            Directive("extern", "symbol", "Declare external symbol"),
            Directive("readonly", "", "Read-only section modifier"),
            Directive("readwrite", "", "Read-write section modifier")
        )

        private val REGISTERS = listOf(
            Register("A", "8-bit Accumulator"),
            Register("B", "8-bit General register (high byte of BC)"),
            Register("C", "8-bit General register (low byte of BC)"),
            Register("D", "8-bit General register (high byte of DE)"),
            Register("E", "8-bit General register (low byte of DE)"),
            Register("H", "8-bit General register (high byte of HL)"),
            Register("L", "8-bit General register (low byte of HL)"),
            Register("F", "8-bit Flag register"),
            Register("AF", "16-bit Accumulator & Flags"),
            Register("BC", "16-bit Register pair"),
            Register("DE", "16-bit Register pair"),
            Register("HL", "16-bit Register pair (Primary pointer)"),
            Register("SP", "16-bit Stack pointer"),
            Register("PC", "16-bit Program counter"),
            Register("IX", "16-bit Index register X"),
            Register("IY", "16-bit Index register Y"),
            Register("IXH", "8-bit High byte of IX"),
            Register("IXL", "8-bit Low byte of IX"),
            Register("IYH", "8-bit High byte of IY"),
            Register("IYL", "8-bit Low byte of IY"),
            Register("XH", "8-bit High byte of IX (alias)"),
            Register("XL", "8-bit Low byte of IX (alias)"),
            Register("YH", "8-bit High byte of IY (alias)"),
            Register("YL", "8-bit Low byte of IY (alias)"),
            Register("I", "8-bit Interrupt vector base register"),
            Register("R", "8-bit Memory refresh register"),
            Register("AF'", "16-bit Alternate Accumulator & Flags"),
            Register("BC'", "16-bit Alternate Register pair"),
            Register("DE'", "16-bit Alternate Register pair"),
            Register("HL'", "16-bit Alternate Register pair"),
            Register("A'", "8-bit Alternate Accumulator"),
            Register("F'", "8-bit Alternate Flag register"),
            Register("B'", "8-bit Alternate B register"),
            Register("C'", "8-bit Alternate C register"),
            Register("D'", "8-bit Alternate D register"),
            Register("E'", "8-bit Alternate E register"),
            Register("H'", "8-bit Alternate H register"),
            Register("L'", "8-bit Alternate L register")
        )

        private val CONDITION_CODES = listOf(
            ConditionCode("NZ", "Condition: Non-Zero (Z=0)"),
            ConditionCode("Z", "Condition: Zero (Z=1)"),
            ConditionCode("NC", "Condition: No Carry (C=0)"),
            ConditionCode("C", "Condition: Carry (C=1)"),
            ConditionCode("PO", "Condition: Parity Odd / No Overflow (P/V=0)"),
            ConditionCode("PE", "Condition: Parity Even / Overflow (P/V=1)"),
            ConditionCode("P", "Condition: Positive / Sign positive (S=0)"),
            ConditionCode("M", "Condition: Minus / Sign negative (S=1)")
        )

        private val ALL_LOOKUP_ELEMENTS: List<LookupElement> by lazy {
            val list = mutableListOf<LookupElement>()

            fun createMnemonicElement(name: String, operands: String, description: String, bold: Boolean = true): LookupElement {
                var builder = LookupElementBuilder.create(name)
                    .withBoldness(bold)
                if (operands.isNotEmpty()) {
                    builder = builder.withTailText(" $operands", true)
                }
                if (description.isNotEmpty()) {
                    builder = builder.withTypeText(description, true)
                }
                return builder
            }

            fun createDirectiveElement(name: String, operands: String, description: String): LookupElement {
                var builder = LookupElementBuilder.create(name)
                if (operands.isNotEmpty()) {
                    builder = builder.withTailText(" $operands", true)
                }
                if (description.isNotEmpty()) {
                    builder = builder.withTypeText(description, true)
                }
                return builder
            }

            fun createRegisterElement(name: String, description: String): LookupElement {
                var builder = LookupElementBuilder.create(name)
                if (description.isNotEmpty()) {
                    builder = builder.withTypeText(description, true)
                }
                return builder
            }

            fun createConditionCodeElement(name: String, description: String): LookupElement {
                var builder = LookupElementBuilder.create(name)
                if (description.isNotEmpty()) {
                    builder = builder.withTypeText(description, true)
                }
                return builder
            }

            // Instructions: uppercase & lowercase variants
            for (instr in INSTRUCTIONS) {
                list.add(createMnemonicElement(instr.name.uppercase(), instr.operands, instr.description, bold = true))
                list.add(createMnemonicElement(instr.name.lowercase(), instr.operands.lowercase(), instr.description, bold = true))
            }

            // Directives: lowercase & uppercase variants
            for (dir in DIRECTIVES) {
                list.add(createDirectiveElement(dir.name.lowercase(), dir.operands, dir.description))
                list.add(createDirectiveElement(dir.name.uppercase(), dir.operands, dir.description))
            }

            // Registers: uppercase & lowercase variants
            for (reg in REGISTERS) {
                list.add(createRegisterElement(reg.name.uppercase(), reg.description))
                list.add(createRegisterElement(reg.name.lowercase(), reg.description))
            }

            // Condition Codes: uppercase & lowercase variants
            for (cc in CONDITION_CODES) {
                list.add(createConditionCodeElement(cc.name.uppercase(), cc.description))
                list.add(createConditionCodeElement(cc.name.lowercase(), cc.description))
            }

            list
        }
    }
}
