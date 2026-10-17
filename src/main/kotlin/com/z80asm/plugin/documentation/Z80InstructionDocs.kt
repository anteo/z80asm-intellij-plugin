package com.z80asm.plugin.documentation

data class FlagState(
    val s: String = "-",
    val z: String = "-",
    val h: String = "-",
    val pv: String = "-",
    val n: String = "-",
    val c: String = "-"
) {
    companion object {
        val NONE = FlagState("-", "-", "-", "-", "-", "-")
        val ALL_MODIFIED = FlagState("↕", "↕", "↕", "V", "↕", "↕")
        val ALL_LOGICAL = FlagState("↕", "↕", "1", "P", "0", "0")
        val ALL_COMPARE = FlagState("↕", "↕", "↕", "V", "1", "↕")
    }
}

data class VariantInfo(
    val syntax: String,
    val timing: String,
    val bytes: Int
)

data class InstructionInfo(
    val mnemonic: String,
    val title: String,
    val syntax: String,
    val description: String,
    val flags: FlagState = FlagState.NONE,
    val variants: List<VariantInfo> = emptyList(),
    val example: String? = null,
    val notes: String? = null,
    val externalUrl: String? = null
)

object Z80InstructionDocs {

    fun getHtmlDocumentation(mnemonic: String): String? {
        val info = INSTRUCTIONS[mnemonic.uppercase()] ?: return null
        val sb = StringBuilder()

        sb.append("<div class='definition'>")
        sb.append("<pre><b>").append(info.mnemonic).append("</b> ").append(escapeHtml(info.syntax)).append("</pre>")
        sb.append("</div>")

        sb.append("<div class='content'>")
        sb.append("<p><b>").append(escapeHtml(info.title)).append("</b></p>")
        sb.append("<p>").append(info.description).append("</p>")

        // Flag table
        sb.append("<p><b>Flags Affected:</b></p>")
        sb.append("<table style='margin-top: 4px; border-collapse: collapse; width: 100%; border: 1px solid #808080;'>")
        sb.append("<tr style='background-color: rgba(128,128,128,0.15);'>")
        sb.append("<th style='padding: 3px 6px; border: 1px solid #808080; text-align: center;'>S (Sign)</th>")
        sb.append("<th style='padding: 3px 6px; border: 1px solid #808080; text-align: center;'>Z (Zero)</th>")
        sb.append("<th style='padding: 3px 6px; border: 1px solid #808080; text-align: center;'>H (Half-Carry)</th>")
        sb.append("<th style='padding: 3px 6px; border: 1px solid #808080; text-align: center;'>P/V (Parity/Overflow)</th>")
        sb.append("<th style='padding: 3px 6px; border: 1px solid #808080; text-align: center;'>N (Add/Sub)</th>")
        sb.append("<th style='padding: 3px 6px; border: 1px solid #808080; text-align: center;'>C (Carry)</th>")
        sb.append("</tr>")
        sb.append("<tr>")
        sb.append("<td style='padding: 3px 6px; border: 1px solid #808080; text-align: center;'><b>").append(info.flags.s).append("</b></td>")
        sb.append("<td style='padding: 3px 6px; border: 1px solid #808080; text-align: center;'><b>").append(info.flags.z).append("</b></td>")
        sb.append("<td style='padding: 3px 6px; border: 1px solid #808080; text-align: center;'><b>").append(info.flags.h).append("</b></td>")
        sb.append("<td style='padding: 3px 6px; border: 1px solid #808080; text-align: center;'><b>").append(info.flags.pv).append("</b></td>")
        sb.append("<td style='padding: 3px 6px; border: 1px solid #808080; text-align: center;'><b>").append(info.flags.n).append("</b></td>")
        sb.append("<td style='padding: 3px 6px; border: 1px solid #808080; text-align: center;'><b>").append(info.flags.c).append("</b></td>")
        sb.append("</tr>")
        sb.append("</table>")
        sb.append("<p style='font-size: 85%; color: gray;'>Legend: <code>-</code> Unaffected, <code>↕</code> Modified, <code>0</code> Cleared, <code>1</code> Set, <code>P</code> Parity, <code>V</code> Overflow, <code>?</code> Undefined</p>")

        // Variants and timing
        if (info.variants.isNotEmpty()) {
            sb.append("<p><b>Variants &amp; Clock Cycles:</b></p>")
            sb.append("<table style='margin-top: 4px; border-collapse: collapse; width: 100%;'>")
            sb.append("<tr style='border-bottom: 1px solid #808080;'>")
            sb.append("<th style='text-align: left; padding: 2px 4px;'>Operand Syntax</th>")
            sb.append("<th style='text-align: left; padding: 2px 4px;'>T-States (Cycles)</th>")
            sb.append("<th style='text-align: right; padding: 2px 4px;'>Bytes</th>")
            sb.append("</tr>")
            for (v in info.variants) {
                sb.append("<tr>")
                sb.append("<td style='padding: 2px 4px;'><code>").append(escapeHtml(v.syntax)).append("</code></td>")
                sb.append("<td style='padding: 2px 4px;'>").append(escapeHtml(v.timing)).append("</td>")
                sb.append("<td style='padding: 2px 4px; text-align: right;'>").append(v.bytes).append("</td>")
                sb.append("</tr>")
            }
            sb.append("</table>")
        }

        // Example
        if (!info.example.isNullOrEmpty()) {
            sb.append("<p><b>Example:</b></p>")
            sb.append("<pre><code>").append(escapeHtml(info.example)).append("</code></pre>")
        }

        // Notes
        if (!info.notes.isNullOrEmpty()) {
            sb.append("<p><b>Notes:</b> ").append(info.notes).append("</p>")
        }

        sb.append("</div>")
        return sb.toString()
    }

    fun getOneLineSummary(mnemonic: String): String? {
        val info = INSTRUCTIONS[mnemonic.uppercase()] ?: return null
        return if (info.syntax.isNotEmpty()) {
            "${info.mnemonic} ${info.syntax} - ${info.title}"
        } else {
            "${info.mnemonic} - ${info.title}"
        }
    }

    fun getExternalUrl(mnemonic: String): String? {
        val info = INSTRUCTIONS[mnemonic.uppercase()] ?: return null
        return info.externalUrl ?: "http://www.z80.info/z80oplist.txt"
    }

    fun hasInstruction(mnemonic: String): Boolean = INSTRUCTIONS.containsKey(mnemonic.uppercase())

    fun getAllMnemonics(): List<String> = INSTRUCTIONS.keys.sorted()

    private fun escapeHtml(text: String): String {
        return text.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
    }

    private val INSTRUCTIONS: Map<String, InstructionInfo> = listOf(
        InstructionInfo(
            mnemonic = "LD",
            title = "Load (Transfer Data)",
            syntax = "dst, src",
            description = "Transfers 8-bit or 16-bit data from the source operand <code>src</code> into the destination operand <code>dst</code>.",
            flags = FlagState("-", "-", "-", "-", "-", "-"),
            variants = listOf(
                VariantInfo("LD r, r'", "4 T-states (1 M-cycle)", 1),
                VariantInfo("LD r, n", "7 T-states (2 M-cycles)", 2),
                VariantInfo("LD r, (HL)", "7 T-states (2 M-cycles)", 1),
                VariantInfo("LD (HL), r", "7 T-states (2 M-cycles)", 1),
                VariantInfo("LD (HL), n", "10 T-states (3 M-cycles)", 2),
                VariantInfo("LD r, (IX+d) / (IY+d)", "19 T-states (5 M-cycles)", 3),
                VariantInfo("LD (IX+d) / (IY+d), r", "19 T-states (5 M-cycles)", 3),
                VariantInfo("LD (IX+d) / (IY+d), n", "19 T-states (5 M-cycles)", 4),
                VariantInfo("LD A, (BC) / (DE)", "7 T-states (2 M-cycles)", 1),
                VariantInfo("LD (BC) / (DE), A", "7 T-states (2 M-cycles)", 1),
                VariantInfo("LD A, (nn)", "13 T-states (4 M-cycles)", 3),
                VariantInfo("LD (nn), A", "13 T-states (4 M-cycles)", 3),
                VariantInfo("LD A, I / LD A, R", "9 T-states (2 M-cycles) [Updates S, Z, H, P/V, N]", 2),
                VariantInfo("LD I, A / LD R, A", "9 T-states (2 M-cycles)", 2),
                VariantInfo("LD dd, nn", "10 T-states (3 M-cycles)", 3),
                VariantInfo("LD IX / IY, nn", "14 T-states (4 M-cycles)", 4),
                VariantInfo("LD HL, (nn)", "16 T-states (5 M-cycles)", 3),
                VariantInfo("LD dd, (nn) / LD IX / IY, (nn)", "20 T-states (6 M-cycles)", 4),
                VariantInfo("LD (nn), HL", "16 T-states (5 M-cycles)", 3),
                VariantInfo("LD (nn), dd / LD (nn), IX / IY", "20 T-states (6 M-cycles)", 4),
                VariantInfo("LD SP, HL", "6 T-states (1 M-cycle)", 1),
                VariantInfo("LD SP, IX / IY", "10 T-states (2 M-cycles)", 2)
            ),
            example = "    LD A, 42h        ; Load immediate hex value into A\n    LD (HL), A       ; Store accumulator into memory pointed by HL\n    LD BC, 1000h     ; Load 16-bit word into BC register pair",
            notes = "Flags are unaffected for general register transfers. <code>LD A, I</code> and <code>LD A, R</code> update S, Z, H=0, P/V=IFF2, N=0.",
            externalUrl = "https://wikiti.brandonw.net/index.php?title=Z80_Instruction_Set#LD"
        ),
        InstructionInfo(
            mnemonic = "PUSH",
            title = "Push Word onto Stack",
            syntax = "qq / IX / IY",
            description = "Pushes the contents of a 16-bit register pair (<code>BC</code>, <code>DE</code>, <code>HL</code>, <code>AF</code>) or index register (<code>IX</code>, <code>IY</code>) onto the stack. The stack pointer SP is decremented by 2.",
            flags = FlagState.NONE,
            variants = listOf(
                VariantInfo("PUSH qq (BC, DE, HL, AF)", "11 T-states (3 M-cycles)", 1),
                VariantInfo("PUSH IX / IY", "15 T-states (4 M-cycles)", 2)
            ),
            example = "    PUSH AF          ; Save accumulator and flags\n    PUSH HL          ; Save HL pointer",
            externalUrl = "https://wikiti.brandonw.net/index.php?title=Z80_Instruction_Set#PUSH"
        ),
        InstructionInfo(
            mnemonic = "POP",
            title = "Pop Word from Stack",
            syntax = "qq / IX / IY",
            description = "Pops two bytes from the stack into the specified 16-bit register pair or index register. The stack pointer SP is incremented by 2.",
            flags = FlagState("↕*", "↕*", "↕*", "↕*", "↕*", "↕*"),
            variants = listOf(
                VariantInfo("POP qq (BC, DE, HL, AF)", "10 T-states (3 M-cycles)", 1),
                VariantInfo("POP IX / IY", "14 T-states (4 M-cycles)", 2)
            ),
            example = "    POP HL           ; Restore HL pointer\n    POP AF           ; Restore accumulator and flags",
            notes = "Flags are unaffected when popping BC, DE, HL, IX, or IY. When popping AF (<code>POP AF</code>), all status flags are replaced with the restored value.",
            externalUrl = "https://wikiti.brandonw.net/index.php?title=Z80_Instruction_Set#POP"
        ),
        InstructionInfo(
            mnemonic = "EX",
            title = "Exchange Register Pairs",
            syntax = "dst, src",
            description = "Exchanges 16-bit register pairs or exchanges the top of stack with a 16-bit register.",
            flags = FlagState.NONE,
            variants = listOf(
                VariantInfo("EX DE, HL", "4 T-states (1 M-cycle)", 1),
                VariantInfo("EX AF, AF'", "4 T-states (1 M-cycle)", 1),
                VariantInfo("EX (SP), HL", "19 T-states (5 M-cycles)", 1),
                VariantInfo("EX (SP), IX / IY", "23 T-states (6 M-cycles)", 2)
            ),
            example = "    EX DE, HL        ; Swap pointer DE with HL\n    EX AF, AF'       ; Switch to alternate accumulator and flags\n    EX (SP), HL      ; Swap top of stack with HL",
            notes = "<code>EX AF, AF'</code> exchanges all flags with the alternate flag register.",
            externalUrl = "https://wikiti.brandonw.net/index.php?title=Z80_Instruction_Set#EX"
        ),
        InstructionInfo(
            mnemonic = "EXX",
            title = "Exchange Register Sets",
            syntax = "",
            description = "Exchanges 16-bit register pairs <code>BC</code>, <code>DE</code>, and <code>HL</code> with their alternate counterparts <code>BC'</code>, <code>DE'</code>, and <code>HL'</code>.",
            flags = FlagState.NONE,
            variants = listOf(
                VariantInfo("EXX", "4 T-states (1 M-cycle)", 1)
            ),
            example = "    EXX              ; Switch to BC', DE', HL' alternate registers",
            externalUrl = "https://wikiti.brandonw.net/index.php?title=Z80_Instruction_Set#EXX"
        ),
        InstructionInfo(
            mnemonic = "ADD",
            title = "Add",
            syntax = "A, s / HL, ss / IX, pp / IY, rr",
            description = "Adds the source operand to the accumulator <code>A</code> (8-bit) or to a 16-bit register pair (<code>HL</code>, <code>IX</code>, <code>IY</code>).",
            flags = FlagState("↕", "↕", "↕", "V", "0", "↕"),
            variants = listOf(
                VariantInfo("ADD A, r", "4 T-states (1 M-cycle)", 1),
                VariantInfo("ADD A, n", "7 T-states (2 M-cycles)", 2),
                VariantInfo("ADD A, (HL)", "7 T-states (2 M-cycles)", 1),
                VariantInfo("ADD A, (IX+d) / (IY+d)", "19 T-states (5 M-cycles)", 3),
                VariantInfo("ADD HL, ss (BC, DE, HL, SP)", "11 T-states (3 M-cycles) [Flags: - - ↕ - 0 ↕]", 1),
                VariantInfo("ADD IX, pp / ADD IY, rr", "15 T-states (4 M-cycles) [Flags: - - ↕ - 0 ↕]", 2)
            ),
            example = "    ADD A, B         ; A = A + B\n    ADD A, 10        ; A = A + 10\n    ADD HL, BC       ; HL = HL + BC",
            notes = "16-bit additions update H, N=0, C, leaving S, Z, P/V unaffected.",
            externalUrl = "https://wikiti.brandonw.net/index.php?title=Z80_Instruction_Set#ADD"
        ),
        InstructionInfo(
            mnemonic = "ADC",
            title = "Add with Carry",
            syntax = "A, s / HL, ss",
            description = "Adds the source operand and the Carry flag (<code>C</code>) to the accumulator <code>A</code> (8-bit) or to <code>HL</code> (16-bit).",
            flags = FlagState("↕", "↕", "↕", "V", "0", "↕"),
            variants = listOf(
                VariantInfo("ADC A, r", "4 T-states (1 M-cycle)", 1),
                VariantInfo("ADC A, n", "7 T-states (2 M-cycles)", 2),
                VariantInfo("ADC A, (HL)", "7 T-states (2 M-cycles)", 1),
                VariantInfo("ADC A, (IX+d) / (IY+d)", "19 T-states (5 M-cycles)", 3),
                VariantInfo("ADC HL, ss (BC, DE, HL, SP)", "15 T-states (4 M-cycles)", 2)
            ),
            example = "    ADC A, C         ; A = A + C + Carry\n    ADC HL, DE       ; 16-bit addition with carry: HL = HL + DE + Carry",
            externalUrl = "https://wikiti.brandonw.net/index.php?title=Z80_Instruction_Set#ADC"
        ),
        InstructionInfo(
            mnemonic = "SUB",
            title = "Subtract",
            syntax = "s",
            description = "Subtracts the source operand from the accumulator <code>A</code> and stores the result in <code>A</code>.",
            flags = FlagState("↕", "↕", "↕", "V", "1", "↕"),
            variants = listOf(
                VariantInfo("SUB r", "4 T-states (1 M-cycle)", 1),
                VariantInfo("SUB n", "7 T-states (2 M-cycles)", 2),
                VariantInfo("SUB (HL)", "7 T-states (2 M-cycles)", 1),
                VariantInfo("SUB (IX+d) / (IY+d)", "19 T-states (5 M-cycles)", 3)
            ),
            example = "    SUB 5            ; A = A - 5\n    SUB B            ; A = A - B",
            externalUrl = "https://wikiti.brandonw.net/index.php?title=Z80_Instruction_Set#SUB"
        ),
        InstructionInfo(
            mnemonic = "SBC",
            title = "Subtract with Carry",
            syntax = "A, s / HL, ss",
            description = "Subtracts the source operand and the Carry flag from the accumulator <code>A</code> (8-bit) or from <code>HL</code> (16-bit).",
            flags = FlagState("↕", "↕", "↕", "V", "1", "↕"),
            variants = listOf(
                VariantInfo("SBC A, r", "4 T-states (1 M-cycle)", 1),
                VariantInfo("SBC A, n", "7 T-states (2 M-cycles)", 2),
                VariantInfo("SBC A, (HL)", "7 T-states (2 M-cycles)", 1),
                VariantInfo("SBC A, (IX+d) / (IY+d)", "19 T-states (5 M-cycles)", 3),
                VariantInfo("SBC HL, ss (BC, DE, HL, SP)", "15 T-states (4 M-cycles)", 2)
            ),
            example = "    SBC A, 1         ; A = A - 1 - Carry\n    SBC HL, BC       ; 16-bit subtraction: HL = HL - BC - Carry",
            externalUrl = "https://wikiti.brandonw.net/index.php?title=Z80_Instruction_Set#SBC"
        ),
        InstructionInfo(
            mnemonic = "AND",
            title = "Logical AND",
            syntax = "s",
            description = "Performs a bitwise logical AND between the source operand and accumulator <code>A</code>, storing the result in <code>A</code>.",
            flags = FlagState("↕", "↕", "1", "P", "0", "0"),
            variants = listOf(
                VariantInfo("AND r", "4 T-states (1 M-cycle)", 1),
                VariantInfo("AND n", "7 T-states (2 M-cycles)", 2),
                VariantInfo("AND (HL)", "7 T-states (2 M-cycles)", 1),
                VariantInfo("AND (IX+d) / (IY+d)", "19 T-states (5 M-cycles)", 3)
            ),
            example = "    AND 0Fh          ; Mask lower nibble of A",
            notes = "P/V flag is set to parity (1 if even number of bits set). Carry is cleared, Half-Carry is set.",
            externalUrl = "https://wikiti.brandonw.net/index.php?title=Z80_Instruction_Set#AND"
        ),
        InstructionInfo(
            mnemonic = "OR",
            title = "Logical OR",
            syntax = "s",
            description = "Performs a bitwise logical OR between the source operand and accumulator <code>A</code>, storing the result in <code>A</code>.",
            flags = FlagState("↕", "↕", "0", "P", "0", "0"),
            variants = listOf(
                VariantInfo("OR r", "4 T-states (1 M-cycle)", 1),
                VariantInfo("OR n", "7 T-states (2 M-cycles)", 2),
                VariantInfo("OR (HL)", "7 T-states (2 M-cycles)", 1),
                VariantInfo("OR (IX+d) / (IY+d)", "19 T-states (5 M-cycles)", 3)
            ),
            example = "    OR A             ; Test A for zero/sign without modifying value",
            notes = "P/V flag is set to parity. Carry and Half-Carry flags are cleared.",
            externalUrl = "https://wikiti.brandonw.net/index.php?title=Z80_Instruction_Set#OR"
        ),
        InstructionInfo(
            mnemonic = "XOR",
            title = "Logical Exclusive OR",
            syntax = "s",
            description = "Performs a bitwise logical XOR between the source operand and accumulator <code>A</code>, storing the result in <code>A</code>.",
            flags = FlagState("↕", "↕", "0", "P", "0", "0"),
            variants = listOf(
                VariantInfo("XOR r", "4 T-states (1 M-cycle)", 1),
                VariantInfo("XOR n", "7 T-states (2 M-cycles)", 2),
                VariantInfo("XOR (HL)", "7 T-states (2 M-cycles)", 1),
                VariantInfo("XOR (IX+d) / (IY+d)", "19 T-states (5 M-cycles)", 3)
            ),
            example = "    XOR A            ; Clear accumulator to 0 and reset Carry flag",
            notes = "Idiomatic and cycle-efficient way to clear A (4 T-states, 1 byte).",
            externalUrl = "https://wikiti.brandonw.net/index.php?title=Z80_Instruction_Set#XOR"
        ),
        InstructionInfo(
            mnemonic = "CP",
            title = "Compare",
            syntax = "s",
            description = "Compares the source operand with accumulator <code>A</code> by computing <code>A - s</code>. Flags are updated according to the result, but the accumulator value is unchanged.",
            flags = FlagState("↕", "↕", "↕", "V", "1", "↕"),
            variants = listOf(
                VariantInfo("CP r", "4 T-states (1 M-cycle)", 1),
                VariantInfo("CP n", "7 T-states (2 M-cycles)", 2),
                VariantInfo("CP (HL)", "7 T-states (2 M-cycles)", 1),
                VariantInfo("CP (IX+d) / (IY+d)", "19 T-states (5 M-cycles)", 3)
            ),
            example = "    CP 10            ; Compare A with 10\n    JR Z, equal      ; Jump if A == 10\n    JR C, less       ; Jump if A < 10 (Carry is set)",
            externalUrl = "https://wikiti.brandonw.net/index.php?title=Z80_Instruction_Set#CP"
        ),
        InstructionInfo(
            mnemonic = "INC",
            title = "Increment",
            syntax = "r / ss / (HL) / (IX+d) / (IY+d)",
            description = "Increments an 8-bit register, 16-bit register pair, or memory location by 1.",
            flags = FlagState("↕", "↕", "↕", "V", "0", "-"),
            variants = listOf(
                VariantInfo("INC r", "4 T-states (1 M-cycle)", 1),
                VariantInfo("INC (HL)", "11 T-states (3 M-cycles)", 1),
                VariantInfo("INC (IX+d) / (IY+d)", "23 T-states (6 M-cycles)", 3),
                VariantInfo("INC ss (BC, DE, HL, SP)", "6 T-states (1 M-cycle) [Flags: unaffected]", 1),
                VariantInfo("INC IX / IY", "10 T-states (2 M-cycles) [Flags: unaffected]", 2)
            ),
            example = "    INC A            ; Increment accumulator\n    INC HL           ; Increment HL pointer (leaves flags intact)",
            notes = "8-bit increments modify S, Z, H, P/V (overflow from 7Fh to 80h), N=0. Carry flag is unaffected. 16-bit increments affect no flags.",
            externalUrl = "https://wikiti.brandonw.net/index.php?title=Z80_Instruction_Set#INC"
        ),
        InstructionInfo(
            mnemonic = "DEC",
            title = "Decrement",
            syntax = "r / ss / (HL) / (IX+d) / (IY+d)",
            description = "Decrements an 8-bit register, 16-bit register pair, or memory location by 1.",
            flags = FlagState("↕", "↕", "↕", "V", "1", "-"),
            variants = listOf(
                VariantInfo("DEC r", "4 T-states (1 M-cycle)", 1),
                VariantInfo("DEC (HL)", "11 T-states (3 M-cycles)", 1),
                VariantInfo("DEC (IX+d) / (IY+d)", "23 T-states (6 M-cycles)", 3),
                VariantInfo("DEC ss (BC, DE, HL, SP)", "6 T-states (1 M-cycle) [Flags: unaffected]", 1),
                VariantInfo("DEC IX / IY", "10 T-states (2 M-cycles) [Flags: unaffected]", 2)
            ),
            example = "    DEC B            ; Decrement loop counter\n    DEC HL           ; Decrement memory pointer",
            notes = "8-bit decrements modify S, Z, H, P/V (overflow from 80h to 7Fh), N=1. Carry flag is unaffected. 16-bit decrements affect no flags.",
            externalUrl = "https://wikiti.brandonw.net/index.php?title=Z80_Instruction_Set#DEC"
        ),
        InstructionInfo(
            mnemonic = "DAA",
            title = "Decimal Adjust Accumulator",
            syntax = "",
            description = "Adjusts accumulator <code>A</code> into two Binary Coded Decimal (BCD) digits following addition or subtraction operations on BCD values.",
            flags = FlagState("↕", "↕", "↕", "P", "-", "↕"),
            variants = listOf(
                VariantInfo("DAA", "4 T-states (1 M-cycle)", 1)
            ),
            example = "    ; BCD Addition: 25 + 38 = 63\n    LD A, 25h\n    ADD A, 38h       ; A = 5Dh\n    DAA              ; A = 63h",
            externalUrl = "https://wikiti.brandonw.net/index.php?title=Z80_Instruction_Set#DAA"
        ),
        InstructionInfo(
            mnemonic = "CPL",
            title = "Complement Accumulator",
            syntax = "",
            description = "Inverts all bits of accumulator <code>A</code> (one's complement: <code>A ← ~A</code>).",
            flags = FlagState("-", "-", "1", "-", "1", "-"),
            variants = listOf(
                VariantInfo("CPL", "4 T-states (1 M-cycle)", 1)
            ),
            example = "    CPL              ; Invert all bits of A",
            externalUrl = "https://wikiti.brandonw.net/index.php?title=Z80_Instruction_Set#CPL"
        ),
        InstructionInfo(
            mnemonic = "NEG",
            title = "Negate Accumulator",
            syntax = "",
            description = "Computes the two's complement of accumulator <code>A</code> (<code>A ← 0 - A</code>).",
            flags = FlagState("↕", "↕", "↕", "V", "1", "↕"),
            variants = listOf(
                VariantInfo("NEG", "8 T-states (2 M-cycles)", 2)
            ),
            example = "    NEG              ; A = -A",
            notes = "Carry flag is set if A was non-zero before execution; cleared if A was 0.",
            externalUrl = "https://wikiti.brandonw.net/index.php?title=Z80_Instruction_Set#NEG"
        ),
        InstructionInfo(
            mnemonic = "CCF",
            title = "Complement Carry Flag",
            syntax = "",
            description = "Inverts the state of the Carry flag (<code>C ← ~C</code>).",
            flags = FlagState("-", "-", "↕", "-", "0", "↕"),
            variants = listOf(
                VariantInfo("CCF", "4 T-states (1 M-cycle)", 1)
            ),
            example = "    CCF              ; Toggle carry flag",
            notes = "Half-carry H is set to previous carry flag state.",
            externalUrl = "https://wikiti.brandonw.net/index.php?title=Z80_Instruction_Set#CCF"
        ),
        InstructionInfo(
            mnemonic = "SCF",
            title = "Set Carry Flag",
            syntax = "",
            description = "Sets the Carry flag to 1 (<code>C ← 1</code>).",
            flags = FlagState("-", "-", "0", "-", "0", "1"),
            variants = listOf(
                VariantInfo("SCF", "4 T-states (1 M-cycle)", 1)
            ),
            example = "    SCF              ; Set carry flag to 1",
            externalUrl = "https://wikiti.brandonw.net/index.php?title=Z80_Instruction_Set#SCF"
        ),
        InstructionInfo(
            mnemonic = "NOP",
            title = "No Operation",
            syntax = "",
            description = "Performs no operation other than advancing the program counter. Consumes 4 clock cycles.",
            flags = FlagState.NONE,
            variants = listOf(
                VariantInfo("NOP", "4 T-states (1 M-cycle)", 1)
            ),
            example = "    NOP              ; Timing delay / placeholder",
            externalUrl = "https://wikiti.brandonw.net/index.php?title=Z80_Instruction_Set#NOP"
        ),
        InstructionInfo(
            mnemonic = "HALT",
            title = "Halt CPU",
            syntax = "",
            description = "Suspends instruction execution until an interrupt (NMI or maskable INT) or hardware reset occurs.",
            flags = FlagState.NONE,
            variants = listOf(
                VariantInfo("HALT", "4 T-states (1 M-cycle)", 1)
            ),
            example = "    HALT             ; Wait for next interrupt",
            externalUrl = "https://wikiti.brandonw.net/index.php?title=Z80_Instruction_Set#HALT"
        ),
        InstructionInfo(
            mnemonic = "STOP",
            title = "Stop CPU",
            syntax = "",
            description = "Puts CPU into ultra-low-power stop mode until button press or external event (Game Boy / Z80 derivative).",
            flags = FlagState.NONE,
            variants = listOf(
                VariantInfo("STOP", "4 T-states", 1)
            ),
            example = "    STOP             ; Low-power halt"
        ),
        InstructionInfo(
            mnemonic = "DI",
            title = "Disable Interrupts",
            syntax = "",
            description = "Disables maskable interrupts by clearing both interrupt flip-flops (<code>IFF1 ← 0</code>, <code>IFF2 ← 0</code>).",
            flags = FlagState.NONE,
            variants = listOf(
                VariantInfo("DI", "4 T-states (1 M-cycle)", 1)
            ),
            example = "    DI               ; Begin critical section",
            externalUrl = "https://wikiti.brandonw.net/index.php?title=Z80_Instruction_Set#DI"
        ),
        InstructionInfo(
            mnemonic = "EI",
            title = "Enable Interrupts",
            syntax = "",
            description = "Enables maskable interrupts by setting both interrupt flip-flops (<code>IFF1 ← 1</code>, <code>IFF2 ← 1</code>). Interrupts become active following execution of the instruction immediately after <code>EI</code>.",
            flags = FlagState.NONE,
            variants = listOf(
                VariantInfo("EI", "4 T-states (1 M-cycle)", 1)
            ),
            example = "    EI               ; End critical section\n    RETI             ; Return from interrupt",
            externalUrl = "https://wikiti.brandonw.net/index.php?title=Z80_Instruction_Set#EI"
        ),
        InstructionInfo(
            mnemonic = "IM",
            title = "Set Interrupt Mode",
            syntax = "0 / 1 / 2",
            description = "Sets the CPU interrupt response mode for maskable interrupts (Mode 0, 1, or 2).",
            flags = FlagState.NONE,
            variants = listOf(
                VariantInfo("IM 0", "8 T-states (2 M-cycles) [Device places instruction on data bus (8080 mode)]", 2),
                VariantInfo("IM 1", "8 T-states (2 M-cycles) [Restart to address 0038h]", 2),
                VariantInfo("IM 2", "8 T-states (2 M-cycles) [Vectored interrupt: I register high byte, bus low byte]", 2)
            ),
            example = "    IM 1             ; Jump to ISR at $0038 on INT\n    IM 2             ; Use vectored interrupt table",
            externalUrl = "https://wikiti.brandonw.net/index.php?title=Z80_Instruction_Set#IM"
        ),
        InstructionInfo(
            mnemonic = "BIT",
            title = "Test Bit",
            syntax = "b, r / (HL) / (IX+d) / (IY+d)",
            description = "Tests bit <code>b</code> (0 to 7) of a register or memory location. The Zero flag <code>Z</code> is set to 1 if the tested bit is 0, and cleared to 0 if the tested bit is 1.",
            flags = FlagState("?", "↕", "1", "?", "0", "-"),
            variants = listOf(
                VariantInfo("BIT b, r", "8 T-states (2 M-cycles)", 2),
                VariantInfo("BIT b, (HL)", "12 T-states (3 M-cycles)", 2),
                VariantInfo("BIT b, (IX+d) / (IY+d)", "20 T-states (5 M-cycles)", 4)
            ),
            example = "    BIT 7, A         ; Test sign bit of accumulator\n    JR NZ, is_set    ; Jump if bit 7 was 1",
            externalUrl = "https://wikiti.brandonw.net/index.php?title=Z80_Instruction_Set#BIT"
        ),
        InstructionInfo(
            mnemonic = "SET",
            title = "Set Bit",
            syntax = "b, r / (HL) / (IX+d) / (IY+d)",
            description = "Sets bit <code>b</code> (0 to 7) of a register or memory location to 1.",
            flags = FlagState.NONE,
            variants = listOf(
                VariantInfo("SET b, r", "8 T-states (2 M-cycles)", 2),
                VariantInfo("SET b, (HL)", "15 T-states (4 M-cycles)", 2),
                VariantInfo("SET b, (IX+d) / (IY+d)", "23 T-states (6 M-cycles)", 4)
            ),
            example = "    SET 0, A         ; Set lowest bit of A to 1",
            externalUrl = "https://wikiti.brandonw.net/index.php?title=Z80_Instruction_Set#SET"
        ),
        InstructionInfo(
            mnemonic = "RES",
            title = "Reset Bit",
            syntax = "b, r / (HL) / (IX+d) / (IY+d)",
            description = "Clears bit <code>b</code> (0 to 7) of a register or memory location to 0.",
            flags = FlagState.NONE,
            variants = listOf(
                VariantInfo("RES b, r", "8 T-states (2 M-cycles)", 2),
                VariantInfo("RES b, (HL)", "15 T-states (4 M-cycles)", 2),
                VariantInfo("RES b, (IX+d) / (IY+d)", "23 T-states (6 M-cycles)", 4)
            ),
            example = "    RES 7, A         ; Clear highest bit of A to 0",
            externalUrl = "https://wikiti.brandonw.net/index.php?title=Z80_Instruction_Set#RES"
        ),
        InstructionInfo(
            mnemonic = "JP",
            title = "Jump",
            syntax = "[cc,] nn / (HL) / (IX) / (IY)",
            description = "Transfers program control to address <code>nn</code> unconditionally or conditionally based on condition code <code>cc</code>.",
            flags = FlagState.NONE,
            variants = listOf(
                VariantInfo("JP nn", "10 T-states (3 M-cycles)", 3),
                VariantInfo("JP cc, nn", "10 T-states (3 M-cycles)", 3),
                VariantInfo("JP (HL)", "4 T-states (1 M-cycle)", 1),
                VariantInfo("JP (IX) / (IY)", "8 T-states (2 M-cycles)", 2)
            ),
            example = "    JP start         ; Unconditional jump to label\n    JP Z, on_zero    ; Jump if Zero flag is set\n    JP (HL)          ; Indirect jump to address held in HL",
            externalUrl = "https://wikiti.brandonw.net/index.php?title=Z80_Instruction_Set#JP"
        ),
        InstructionInfo(
            mnemonic = "JR",
            title = "Relative Jump",
            syntax = "[cc,] offset",
            description = "Transfers program control relative to current Program Counter by a signed 8-bit offset (-128 to +127 bytes).",
            flags = FlagState.NONE,
            variants = listOf(
                VariantInfo("JR offset", "12 T-states (3 M-cycles)", 2),
                VariantInfo("JR cc, offset (condition met)", "12 T-states (3 M-cycles)", 2),
                VariantInfo("JR cc, offset (condition not met)", "7 T-states (2 M-cycles)", 2)
            ),
            example = "    JR loop          ; Short relative jump\n    JR NZ, retry     ; Jump if not zero (NZ, Z, NC, C supported)",
            notes = "Supported condition codes for <code>JR</code> are <code>NZ</code>, <code>Z</code>, <code>NC</code>, and <code>C</code>.",
            externalUrl = "https://wikiti.brandonw.net/index.php?title=Z80_Instruction_Set#JR"
        ),
        InstructionInfo(
            mnemonic = "CALL",
            title = "Call Subroutine",
            syntax = "[cc,] nn",
            description = "Pushes the return address (PC of next instruction) onto the stack and jumps to address <code>nn</code> unconditionally or if condition <code>cc</code> is met.",
            flags = FlagState.NONE,
            variants = listOf(
                VariantInfo("CALL nn", "17 T-states (5 M-cycles)", 3),
                VariantInfo("CALL cc, nn (condition met)", "17 T-states (5 M-cycles)", 3),
                VariantInfo("CALL cc, nn (condition not met)", "10 T-states (3 M-cycles)", 3)
            ),
            example = "    CALL print_char  ; Call routine\n    CALL Z, init     ; Call only if Zero flag is set",
            externalUrl = "https://wikiti.brandonw.net/index.php?title=Z80_Instruction_Set#CALL"
        ),
        InstructionInfo(
            mnemonic = "RET",
            title = "Return from Subroutine",
            syntax = "[cc]",
            description = "Pops the return address from the stack into Program Counter (PC) unconditionally or if condition <code>cc</code> is met.",
            flags = FlagState.NONE,
            variants = listOf(
                VariantInfo("RET", "10 T-states (3 M-cycles)", 1),
                VariantInfo("RET cc (condition met)", "11 T-states (3 M-cycles)", 1),
                VariantInfo("RET cc (condition not met)", "5 T-states (1 M-cycle)", 1)
            ),
            example = "    RET              ; Return to caller\n    RET NZ           ; Return early if not zero",
            externalUrl = "https://wikiti.brandonw.net/index.php?title=Z80_Instruction_Set#RET"
        ),
        InstructionInfo(
            mnemonic = "RETI",
            title = "Return from Interrupt",
            syntax = "",
            description = "Returns from an interrupt service routine and notifies daisy-chained Z80 peripherals that interrupt servicing is complete.",
            flags = FlagState.NONE,
            variants = listOf(
                VariantInfo("RETI", "14 T-states (4 M-cycles)", 2)
            ),
            example = "    RETI             ; Return from hardware ISR",
            externalUrl = "https://wikiti.brandonw.net/index.php?title=Z80_Instruction_Set#RETI"
        ),
        InstructionInfo(
            mnemonic = "RETN",
            title = "Return from Non-Maskable Interrupt",
            syntax = "",
            description = "Returns from a Non-Maskable Interrupt (NMI) service routine and restores <code>IFF1</code> from <code>IFF2</code>.",
            flags = FlagState.NONE,
            variants = listOf(
                VariantInfo("RETN", "14 T-states (4 M-cycles)", 2)
            ),
            example = "    RETN             ; Return from NMI handler",
            externalUrl = "https://wikiti.brandonw.net/index.php?title=Z80_Instruction_Set#RETN"
        ),
        InstructionInfo(
            mnemonic = "RST",
            title = "Restart",
            syntax = "p",
            description = "Pushes PC onto stack and jumps to one of 8 fixed page-zero vectors: <code>00h</code>, <code>08h</code>, <code>10h</code>, <code>18h</code>, <code>20h</code>, <code>28h</code>, <code>30h</code>, <code>38h</code>.",
            flags = FlagState.NONE,
            variants = listOf(
                VariantInfo("RST p ($00, $08, $10, $18, $20, $28, $30, $38)", "11 T-states (3 M-cycles)", 1)
            ),
            example = "    RST 10h          ; Single-byte fast call to vector $10",
            notes = "Fast single-byte call (11 T-states vs 17 for CALL).",
            externalUrl = "https://wikiti.brandonw.net/index.php?title=Z80_Instruction_Set#RST"
        ),
        InstructionInfo(
            mnemonic = "DJNZ",
            title = "Decrement B and Jump if Not Zero",
            syntax = "offset",
            description = "Decrements register <code>B</code> by 1. If <code>B != 0</code>, performs a relative jump by <code>offset</code>. If <code>B == 0</code>, execution continues to the next instruction.",
            flags = FlagState.NONE,
            variants = listOf(
                VariantInfo("DJNZ offset (B != 0, jumps)", "13 T-states (3 M-cycles)", 2),
                VariantInfo("DJNZ offset (B == 0, falls through)", "8 T-states (2 M-cycles)", 2)
            ),
            example = "    LD B, 10         ; Loop 10 times\nloop:\n    ; ... work ...\n    DJNZ loop        ; Decrement B and loop while B > 0",
            notes = "Flags are completely unaffected, including Z and Carry.",
            externalUrl = "https://wikiti.brandonw.net/index.php?title=Z80_Instruction_Set#DJNZ"
        ),
        InstructionInfo(
            mnemonic = "RLCA",
            title = "Rotate Left Circular Accumulator",
            syntax = "",
            description = "Rotates accumulator <code>A</code> left by 1 bit. Bit 7 is copied to both Carry flag and Bit 0.",
            flags = FlagState("-", "-", "0", "-", "0", "↕"),
            variants = listOf(
                VariantInfo("RLCA", "4 T-states (1 M-cycle)", 1)
            ),
            example = "    RLCA             ; Rotate accumulator left circular (fast)",
            externalUrl = "https://wikiti.brandonw.net/index.php?title=Z80_Instruction_Set#RLCA"
        ),
        InstructionInfo(
            mnemonic = "RRCA",
            title = "Rotate Right Circular Accumulator",
            syntax = "",
            description = "Rotates accumulator <code>A</code> right by 1 bit. Bit 0 is copied to both Carry flag and Bit 7.",
            flags = FlagState("-", "-", "0", "-", "0", "↕"),
            variants = listOf(
                VariantInfo("RRCA", "4 T-states (1 M-cycle)", 1)
            ),
            example = "    RRCA             ; Rotate accumulator right circular (fast)",
            externalUrl = "https://wikiti.brandonw.net/index.php?title=Z80_Instruction_Set#RRCA"
        ),
        InstructionInfo(
            mnemonic = "RLA",
            title = "Rotate Left Accumulator through Carry",
            syntax = "",
            description = "Rotates accumulator <code>A</code> left through Carry. Bit 7 moves into Carry, and the previous Carry moves into Bit 0.",
            flags = FlagState("-", "-", "0", "-", "0", "↕"),
            variants = listOf(
                VariantInfo("RLA", "4 T-states (1 M-cycle)", 1)
            ),
            example = "    RLA              ; Rotate accumulator left through Carry (fast)",
            externalUrl = "https://wikiti.brandonw.net/index.php?title=Z80_Instruction_Set#RLA"
        ),
        InstructionInfo(
            mnemonic = "RRA",
            title = "Rotate Right Accumulator through Carry",
            syntax = "",
            description = "Rotates accumulator <code>A</code> right through Carry. Bit 0 moves into Carry, and the previous Carry moves into Bit 7.",
            flags = FlagState("-", "-", "0", "-", "0", "↕"),
            variants = listOf(
                VariantInfo("RRA", "4 T-states (1 M-cycle)", 1)
            ),
            example = "    RRA              ; Rotate accumulator right through Carry (fast)",
            externalUrl = "https://wikiti.brandonw.net/index.php?title=Z80_Instruction_Set#RRA"
        ),
        InstructionInfo(
            mnemonic = "RLC",
            title = "Rotate Left Circular",
            syntax = "r / (HL) / (IX+d) / (IY+d)",
            description = "Rotates operand left by 1 bit. Bit 7 is copied to both Carry flag and Bit 0.",
            flags = FlagState("↕", "↕", "0", "P", "0", "↕"),
            variants = listOf(
                VariantInfo("RLC r", "8 T-states (2 M-cycles)", 2),
                VariantInfo("RLC (HL)", "15 T-states (4 M-cycles)", 2),
                VariantInfo("RLC (IX+d) / (IY+d)", "23 T-states (6 M-cycles)", 4)
            ),
            example = "    RLC B            ; Rotate B left circular",
            externalUrl = "https://wikiti.brandonw.net/index.php?title=Z80_Instruction_Set#RLC"
        ),
        InstructionInfo(
            mnemonic = "RRC",
            title = "Rotate Right Circular",
            syntax = "r / (HL) / (IX+d) / (IY+d)",
            description = "Rotates operand right by 1 bit. Bit 0 is copied to both Carry flag and Bit 7.",
            flags = FlagState("↕", "↕", "0", "P", "0", "↕"),
            variants = listOf(
                VariantInfo("RRC r", "8 T-states (2 M-cycles)", 2),
                VariantInfo("RRC (HL)", "15 T-states (4 M-cycles)", 2),
                VariantInfo("RRC (IX+d) / (IY+d)", "23 T-states (6 M-cycles)", 4)
            ),
            example = "    RRC C            ; Rotate C right circular",
            externalUrl = "https://wikiti.brandonw.net/index.php?title=Z80_Instruction_Set#RRC"
        ),
        InstructionInfo(
            mnemonic = "RL",
            title = "Rotate Left through Carry",
            syntax = "r / (HL) / (IX+d) / (IY+d)",
            description = "Rotates operand left through Carry. Bit 7 moves into Carry, and previous Carry moves into Bit 0.",
            flags = FlagState("↕", "↕", "0", "P", "0", "↕"),
            variants = listOf(
                VariantInfo("RL r", "8 T-states (2 M-cycles)", 2),
                VariantInfo("RL (HL)", "15 T-states (4 M-cycles)", 2),
                VariantInfo("RL (IX+d) / (IY+d)", "23 T-states (6 M-cycles)", 4)
            ),
            example = "    RL D             ; Rotate D left through Carry",
            externalUrl = "https://wikiti.brandonw.net/index.php?title=Z80_Instruction_Set#RL"
        ),
        InstructionInfo(
            mnemonic = "RR",
            title = "Rotate Right through Carry",
            syntax = "r / (HL) / (IX+d) / (IY+d)",
            description = "Rotates operand right through Carry. Bit 0 moves into Carry, and previous Carry moves into Bit 7.",
            flags = FlagState("↕", "↕", "0", "P", "0", "↕"),
            variants = listOf(
                VariantInfo("RR r", "8 T-states (2 M-cycles)", 2),
                VariantInfo("RR (HL)", "15 T-states (4 M-cycles)", 2),
                VariantInfo("RR (IX+d) / (IY+d)", "23 T-states (6 M-cycles)", 4)
            ),
            example = "    RR E             ; Rotate E right through Carry",
            externalUrl = "https://wikiti.brandonw.net/index.php?title=Z80_Instruction_Set#RR"
        ),
        InstructionInfo(
            mnemonic = "SLA",
            title = "Shift Left Arithmetic",
            syntax = "r / (HL) / (IX+d) / (IY+d)",
            description = "Shifts operand left by 1 bit. Bit 7 moves into Carry flag, and Bit 0 is reset to 0.",
            flags = FlagState("↕", "↕", "0", "P", "0", "↕"),
            variants = listOf(
                VariantInfo("SLA r", "8 T-states (2 M-cycles)", 2),
                VariantInfo("SLA (HL)", "15 T-states (4 M-cycles)", 2),
                VariantInfo("SLA (IX+d) / (IY+d)", "23 T-states (6 M-cycles)", 4)
            ),
            example = "    SLA A            ; Multiply A by 2 (arithmetic shift left)",
            externalUrl = "https://wikiti.brandonw.net/index.php?title=Z80_Instruction_Set#SLA"
        ),
        InstructionInfo(
            mnemonic = "SRA",
            title = "Shift Right Arithmetic",
            syntax = "r / (HL) / (IX+d) / (IY+d)",
            description = "Shifts operand right by 1 bit. Bit 0 moves into Carry flag, while Bit 7 (sign bit) remains unchanged.",
            flags = FlagState("↕", "↕", "0", "P", "0", "↕"),
            variants = listOf(
                VariantInfo("SRA r", "8 T-states (2 M-cycles)", 2),
                VariantInfo("SRA (HL)", "15 T-states (4 M-cycles)", 2),
                VariantInfo("SRA (IX+d) / (IY+d)", "23 T-states (6 M-cycles)", 4)
            ),
            example = "    SRA A            ; Signed divide A by 2 (preserves sign bit)",
            externalUrl = "https://wikiti.brandonw.net/index.php?title=Z80_Instruction_Set#SRA"
        ),
        InstructionInfo(
            mnemonic = "SRL",
            title = "Shift Right Logical",
            syntax = "r / (HL) / (IX+d) / (IY+d)",
            description = "Shifts operand right by 1 bit. Bit 0 moves into Carry flag, and Bit 7 is reset to 0.",
            flags = FlagState("↕", "↕", "0", "P", "0", "↕"),
            variants = listOf(
                VariantInfo("SRL r", "8 T-states (2 M-cycles)", 2),
                VariantInfo("SRL (HL)", "15 T-states (4 M-cycles)", 2),
                VariantInfo("SRL (IX+d) / (IY+d)", "23 T-states (6 M-cycles)", 4)
            ),
            example = "    SRL A            ; Unsigned divide A by 2 (logical shift right)",
            externalUrl = "https://wikiti.brandonw.net/index.php?title=Z80_Instruction_Set#SRL"
        ),
        InstructionInfo(
            mnemonic = "SLL",
            title = "Shift Left Logical (Undocumented)",
            syntax = "r / (HL) / (IX+d) / (IY+d)",
            description = "Undocumented instruction: shifts operand left by 1 bit. Bit 7 moves into Carry flag, and Bit 0 is set to 1.",
            flags = FlagState("↕", "↕", "0", "P", "0", "↕"),
            variants = listOf(
                VariantInfo("SLL r", "8 T-states (2 M-cycles)", 2),
                VariantInfo("SLL (HL)", "15 T-states (4 M-cycles)", 2),
                VariantInfo("SLL (IX+d) / (IY+d)", "23 T-states (6 M-cycles)", 4)
            ),
            example = "    SLL A            ; Undocumented: Shift left and insert 1 into bit 0",
            notes = "Also known as <code>SL1</code>."
        ),
        InstructionInfo(
            mnemonic = "SL1",
            title = "Shift Left Logical (Alias for SLL)",
            syntax = "r / (HL) / (IX+d) / (IY+d)",
            description = "Alias for undocumented instruction <code>SLL</code>. Shifts operand left by 1 bit, moving Bit 7 into Carry and inserting 1 into Bit 0.",
            flags = FlagState("↕", "↕", "0", "P", "0", "↕"),
            variants = listOf(
                VariantInfo("SL1 r", "8 T-states (2 M-cycles)", 2),
                VariantInfo("SL1 (HL)", "15 T-states (4 M-cycles)", 2)
            ),
            example = "    SL1 A            ; Shift left and insert 1 into bit 0"
        ),
        InstructionInfo(
            mnemonic = "RLD",
            title = "Rotate Left Decimal",
            syntax = "",
            description = "Rotates 4-bit nibbles between low nibble of accumulator <code>A</code> and memory byte <code>(HL)</code> to the left.",
            flags = FlagState("↕", "↕", "0", "P", "0", "-"),
            variants = listOf(
                VariantInfo("RLD", "18 T-states (5 M-cycles)", 2)
            ),
            example = "    RLD              ; BCD digit rotate left",
            externalUrl = "https://wikiti.brandonw.net/index.php?title=Z80_Instruction_Set#RLD"
        ),
        InstructionInfo(
            mnemonic = "RRD",
            title = "Rotate Right Decimal",
            syntax = "",
            description = "Rotates 4-bit nibbles between low nibble of accumulator <code>A</code> and memory byte <code>(HL)</code> to the right.",
            flags = FlagState("↕", "↕", "0", "P", "0", "-"),
            variants = listOf(
                VariantInfo("RRD", "18 T-states (5 M-cycles)", 2)
            ),
            example = "    RRD              ; BCD digit rotate right",
            externalUrl = "https://wikiti.brandonw.net/index.php?title=Z80_Instruction_Set#RRD"
        ),
        InstructionInfo(
            mnemonic = "LDI",
            title = "Block Load with Increment",
            syntax = "",
            description = "Transfers one byte from <code>(HL)</code> to <code>(DE)</code>, increments both <code>HL</code> and <code>DE</code>, and decrements counter <code>BC</code>.",
            flags = FlagState("-", "-", "0", "↕*", "0", "-"),
            variants = listOf(
                VariantInfo("LDI", "16 T-states (4 M-cycles)", 2)
            ),
            example = "    LDI              ; Transfer single byte and step pointers",
            notes = "P/V flag is set to 1 if BC != 0 after decrement; cleared to 0 if BC == 0.",
            externalUrl = "https://wikiti.brandonw.net/index.php?title=Z80_Instruction_Set#LDI"
        ),
        InstructionInfo(
            mnemonic = "LDIR",
            title = "Block Load and Repeat",
            syntax = "",
            description = "Repeatedly executes <code>LDI</code> until byte counter <code>BC</code> reaches zero. Copies <code>BC</code> bytes from source <code>HL</code> to destination <code>DE</code>.",
            flags = FlagState("-", "-", "0", "0", "0", "-"),
            variants = listOf(
                VariantInfo("LDIR (while BC != 0)", "21 T-states (5 M-cycles)", 2),
                VariantInfo("LDIR (when BC == 0, completes)", "16 T-states (4 M-cycles)", 2)
            ),
            example = "    LD HL, src_buf   ; Source address\n    LD DE, dst_buf   ; Destination address\n    LD BC, 256       ; Number of bytes to copy\n    LDIR             ; Block copy memory",
            notes = "P/V flag is reset to 0 upon completion.",
            externalUrl = "https://wikiti.brandonw.net/index.php?title=Z80_Instruction_Set#LDIR"
        ),
        InstructionInfo(
            mnemonic = "LDD",
            title = "Block Load with Decrement",
            syntax = "",
            description = "Transfers one byte from <code>(HL)</code> to <code>(DE)</code>, decrements both <code>HL</code> and <code>DE</code>, and decrements counter <code>BC</code>.",
            flags = FlagState("-", "-", "0", "↕*", "0", "-"),
            variants = listOf(
                VariantInfo("LDD", "16 T-states (4 M-cycles)", 2)
            ),
            example = "    LDD              ; Transfer single byte stepping backwards",
            notes = "P/V flag is set to 1 if BC != 0; cleared to 0 if BC == 0.",
            externalUrl = "https://wikiti.brandonw.net/index.php?title=Z80_Instruction_Set#LDD"
        ),
        InstructionInfo(
            mnemonic = "LDDR",
            title = "Block Load with Decrement and Repeat",
            syntax = "",
            description = "Repeatedly executes <code>LDD</code> until byte counter <code>BC</code> reaches zero.",
            flags = FlagState("-", "-", "0", "0", "0", "-"),
            variants = listOf(
                VariantInfo("LDDR (while BC != 0)", "21 T-states (5 M-cycles)", 2),
                VariantInfo("LDDR (when BC == 0, completes)", "16 T-states (4 M-cycles)", 2)
            ),
            example = "    LDDR             ; Block copy memory in reverse",
            notes = "Ideal for overlapping memory blocks when copying to higher addresses.",
            externalUrl = "https://wikiti.brandonw.net/index.php?title=Z80_Instruction_Set#LDDR"
        ),
        InstructionInfo(
            mnemonic = "CPI",
            title = "Block Compare with Increment",
            syntax = "",
            description = "Compares accumulator <code>A</code> with memory byte at <code>(HL)</code>, increments pointer <code>HL</code>, and decrements byte counter <code>BC</code>.",
            flags = FlagState("↕", "↕", "↕", "↕*", "1", "-"),
            variants = listOf(
                VariantInfo("CPI", "16 T-states (4 M-cycles)", 2)
            ),
            example = "    CPI              ; Compare A with (HL), advance HL, decrement BC",
            notes = "Zero flag Z is set if A == (HL). P/V is set if BC != 0.",
            externalUrl = "https://wikiti.brandonw.net/index.php?title=Z80_Instruction_Set#CPI"
        ),
        InstructionInfo(
            mnemonic = "CPIR",
            title = "Block Compare and Repeat",
            syntax = "",
            description = "Repeatedly executes <code>CPI</code> until a match is found (<code>A == (HL)</code>, so <code>Z=1</code>) or counter <code>BC</code> reaches zero.",
            flags = FlagState("↕", "↕", "↕", "↕*", "1", "-"),
            variants = listOf(
                VariantInfo("CPIR (while BC != 0 and A != (HL))", "21 T-states (5 M-cycles)", 2),
                VariantInfo("CPIR (match found or BC == 0)", "16 T-states (4 M-cycles)", 2)
            ),
            example = "    LD HL, string    ; Buffer start\n    LD BC, 100       ; Max length\n    XOR A            ; Search for null terminator (0)\n    CPIR             ; Search until found or length exhausted\n    JR Z, found",
            externalUrl = "https://wikiti.brandonw.net/index.php?title=Z80_Instruction_Set#CPIR"
        ),
        InstructionInfo(
            mnemonic = "CPD",
            title = "Block Compare with Decrement",
            syntax = "",
            description = "Compares accumulator <code>A</code> with memory byte at <code>(HL)</code>, decrements pointer <code>HL</code>, and decrements byte counter <code>BC</code>.",
            flags = FlagState("↕", "↕", "↕", "↕*", "1", "-"),
            variants = listOf(
                VariantInfo("CPD", "16 T-states (4 M-cycles)", 2)
            ),
            example = "    CPD              ; Compare stepping backwards",
            externalUrl = "https://wikiti.brandonw.net/index.php?title=Z80_Instruction_Set#CPD"
        ),
        InstructionInfo(
            mnemonic = "CPDR",
            title = "Block Compare with Decrement and Repeat",
            syntax = "",
            description = "Repeatedly executes <code>CPD</code> backwards until a match is found or counter <code>BC</code> reaches zero.",
            flags = FlagState("↕", "↕", "↕", "↕*", "1", "-"),
            variants = listOf(
                VariantInfo("CPDR (while BC != 0 and A != (HL))", "21 T-states (5 M-cycles)", 2),
                VariantInfo("CPDR (match found or BC == 0)", "16 T-states (4 M-cycles)", 2)
            ),
            example = "    CPDR             ; Search buffer backwards",
            externalUrl = "https://wikiti.brandonw.net/index.php?title=Z80_Instruction_Set#CPDR"
        ),
        InstructionInfo(
            mnemonic = "IN",
            title = "Input from Port",
            syntax = "A, (n) / r, (C)",
            description = "Reads a byte from the specified hardware I/O port into the destination register.",
            flags = FlagState("↕*", "↕*", "0*", "P*", "0*", "-"),
            variants = listOf(
                VariantInfo("IN A, (n)", "11 T-states (3 M-cycles) [Flags: unaffected]", 2),
                VariantInfo("IN r, (C)", "12 T-states (3 M-cycles) [Updates S, Z, H=0, P/V=parity, N=0]", 2),
                VariantInfo("IN (C) [Undocumented, tests port]", "12 T-states (3 M-cycles) [Updates flags only]", 2)
            ),
            example = "    IN A, (10h)      ; Read port 10h into accumulator\n    IN B, (C)        ; Read port in C into register B (updates flags)",
            notes = "<code>IN r, (C)</code> updates S, Z, H=0, P/V=parity, N=0. <code>IN A, (n)</code> does not affect flags.",
            externalUrl = "https://wikiti.brandonw.net/index.php?title=Z80_Instruction_Set#IN"
        ),
        InstructionInfo(
            mnemonic = "OUT",
            title = "Output to Port",
            syntax = "(n), A / (C), r",
            description = "Writes a byte from the source register to the specified hardware I/O port.",
            flags = FlagState.NONE,
            variants = listOf(
                VariantInfo("OUT (n), A", "11 T-states (3 M-cycles)", 2),
                VariantInfo("OUT (C), r", "12 T-states (3 M-cycles)", 2),
                VariantInfo("OUT (C), 0 [Undocumented]", "12 T-states (3 M-cycles)", 2)
            ),
            example = "    OUT (10h), A     ; Write A to port 10h\n    OUT (C), B       ; Write B to port specified by C",
            externalUrl = "https://wikiti.brandonw.net/index.php?title=Z80_Instruction_Set#OUT"
        ),
        InstructionInfo(
            mnemonic = "INI",
            title = "Block Input with Increment",
            syntax = "",
            description = "Reads a byte from port <code>(C)</code> into memory at <code>(HL)</code>, increments pointer <code>HL</code>, and decrements counter <code>B</code>.",
            flags = FlagState("?", "↕*", "?", "?", "1", "-"),
            variants = listOf(
                VariantInfo("INI", "16 T-states (4 M-cycles)", 2)
            ),
            example = "    INI              ; Input byte from port C to (HL), HL++, B--",
            notes = "Zero flag Z is set if B == 0.",
            externalUrl = "https://wikiti.brandonw.net/index.php?title=Z80_Instruction_Set#INI"
        ),
        InstructionInfo(
            mnemonic = "INIR",
            title = "Block Input and Repeat",
            syntax = "",
            description = "Repeatedly executes <code>INI</code> until counter <code>B</code> reaches zero. Reads a block of <code>B</code> bytes from port <code>(C)</code> into memory at <code>HL</code>.",
            flags = FlagState("?", "1", "?", "?", "1", "-"),
            variants = listOf(
                VariantInfo("INIR (while B != 0)", "21 T-states (5 M-cycles)", 2),
                VariantInfo("INIR (when B == 0, completes)", "16 T-states (4 M-cycles)", 2)
            ),
            example = "    LD HL, buffer\n    LD B, 64         ; Read 64 bytes\n    LD C, data_port\n    INIR",
            externalUrl = "https://wikiti.brandonw.net/index.php?title=Z80_Instruction_Set#INIR"
        ),
        InstructionInfo(
            mnemonic = "IND",
            title = "Block Input with Decrement",
            syntax = "",
            description = "Reads a byte from port <code>(C)</code> into memory at <code>(HL)</code>, decrements pointer <code>HL</code>, and decrements counter <code>B</code>.",
            flags = FlagState("?", "↕*", "?", "?", "1", "-"),
            variants = listOf(
                VariantInfo("IND", "16 T-states (4 M-cycles)", 2)
            ),
            example = "    IND              ; Input byte, decrement HL and B",
            externalUrl = "https://wikiti.brandonw.net/index.php?title=Z80_Instruction_Set#IND"
        ),
        InstructionInfo(
            mnemonic = "INDR",
            title = "Block Input with Decrement and Repeat",
            syntax = "",
            description = "Repeatedly executes <code>IND</code> until counter <code>B</code> reaches zero.",
            flags = FlagState("?", "1", "?", "?", "1", "-"),
            variants = listOf(
                VariantInfo("INDR (while B != 0)", "21 T-states (5 M-cycles)", 2),
                VariantInfo("INDR (when B == 0, completes)", "16 T-states (4 M-cycles)", 2)
            ),
            example = "    INDR             ; Read port block backwards",
            externalUrl = "https://wikiti.brandonw.net/index.php?title=Z80_Instruction_Set#INDR"
        ),
        InstructionInfo(
            mnemonic = "OUTI",
            title = "Block Output with Increment",
            syntax = "",
            description = "Writes a byte from memory at <code>(HL)</code> to port <code>(C)</code>, increments pointer <code>HL</code>, and decrements counter <code>B</code>.",
            flags = FlagState("?", "↕*", "?", "?", "1", "-"),
            variants = listOf(
                VariantInfo("OUTI", "16 T-states (4 M-cycles)", 2)
            ),
            example = "    OUTI             ; Output byte from (HL) to port C, HL++, B--",
            notes = "Zero flag Z is set if B == 0.",
            externalUrl = "https://wikiti.brandonw.net/index.php?title=Z80_Instruction_Set#OUTI"
        ),
        InstructionInfo(
            mnemonic = "OTIR",
            title = "Block Output and Repeat",
            syntax = "",
            description = "Repeatedly executes <code>OUTI</code> until counter <code>B</code> reaches zero. Transmits a block of <code>B</code> bytes from memory at <code>HL</code> to port <code>(C)</code>.",
            flags = FlagState("?", "1", "?", "?", "1", "-"),
            variants = listOf(
                VariantInfo("OTIR (while B != 0)", "21 T-states (5 M-cycles)", 2),
                VariantInfo("OTIR (when B == 0, completes)", "16 T-states (4 M-cycles)", 2)
            ),
            example = "    LD HL, buffer\n    LD B, 64         ; Write 64 bytes\n    LD C, data_port\n    OTIR",
            externalUrl = "https://wikiti.brandonw.net/index.php?title=Z80_Instruction_Set#OTIR"
        ),
        InstructionInfo(
            mnemonic = "OUTD",
            title = "Block Output with Decrement",
            syntax = "",
            description = "Writes a byte from memory at <code>(HL)</code> to port <code>(C)</code>, decrements pointer <code>HL</code>, and decrements counter <code>B</code>.",
            flags = FlagState("?", "↕*", "?", "?", "1", "-"),
            variants = listOf(
                VariantInfo("OUTD", "16 T-states (4 M-cycles)", 2)
            ),
            example = "    OUTD             ; Output byte, decrement HL and B",
            externalUrl = "https://wikiti.brandonw.net/index.php?title=Z80_Instruction_Set#OUTD"
        ),
        InstructionInfo(
            mnemonic = "OTDR",
            title = "Block Output with Decrement and Repeat",
            syntax = "",
            description = "Repeatedly executes <code>OUTD</code> until counter <code>B</code> reaches zero.",
            flags = FlagState("?", "1", "?", "?", "1", "-"),
            variants = listOf(
                VariantInfo("OTDR (while B != 0)", "21 T-states (5 M-cycles)", 2),
                VariantInfo("OTDR (when B == 0, completes)", "16 T-states (4 M-cycles)", 2)
            ),
            example = "    OTDR             ; Write port block backwards",
            externalUrl = "https://wikiti.brandonw.net/index.php?title=Z80_Instruction_Set#OTDR"
        ),
        InstructionInfo(
            mnemonic = "CB",
            title = "Bit / Shift Instruction Prefix",
            syntax = "",
            description = "Instruction prefix opcode that introduces bit manipulation, rotate, and shift instructions (<code>BIT</code>, <code>SET</code>, <code>RES</code>, <code>RLC</code>, <code>RRC</code>, <code>RL</code>, <code>RR</code>, <code>SLA</code>, <code>SRA</code>, <code>SRL</code>).",
            flags = FlagState.NONE,
            variants = listOf(
                VariantInfo("CB xx", "Prefix byte", 1)
            ),
            example = "    ; Opcode prefix for bit manipulation instructions"
        )
    ).associateBy { it.mnemonic.uppercase() }
}
