package com.z80asm.plugin.documentation

data class RegisterInfo(
    val name: String,
    val bitWidth: Int,
    val title: String,
    val description: String,
    val pair: String? = null,
    val alternate: String? = null,
    val flagBits: String? = null
)

object Z80RegisterDocs {

    fun getHtmlDocumentation(regName: String): String? {
        val info = REGISTERS[regName.uppercase()] ?: return null
        val sb = StringBuilder()

        sb.append("<div class='definition'>")
        sb.append("<pre><b>").append(info.name).append("</b> (").append(info.bitWidth).append("-bit Register)</pre>")
        sb.append("</div>")

        sb.append("<div class='content'>")
        sb.append("<p><b>").append(escapeHtml(info.title)).append("</b></p>")
        sb.append("<p>").append(info.description).append("</p>")

        if (info.pair != null) {
            sb.append("<p><b>Register Pair:</b> <code>").append(info.pair).append("</code></p>")
        }
        if (info.alternate != null) {
            sb.append("<p><b>Alternate Shadow Register:</b> <code>").append(info.alternate).append("</code></p>")
        }
        if (info.flagBits != null) {
            sb.append("<p><b>Flag Bit Mapping (Bit 7 to 0):</b></p>")
            sb.append("<p><code>").append(info.flagBits).append("</code></p>")
        }

        sb.append("</div>")
        return sb.toString()
    }

    fun getOneLineSummary(regName: String): String? {
        val info = REGISTERS[regName.uppercase()] ?: return null
        return "${info.name} (${info.bitWidth}-bit) - ${info.title}"
    }

    fun hasRegister(regName: String): Boolean = REGISTERS.containsKey(regName.uppercase())

    fun getAllRegisters(): List<String> = REGISTERS.keys.sorted()

    private fun escapeHtml(text: String): String {
        return text.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
    }

    private val REGISTERS: Map<String, RegisterInfo> = listOf(
        RegisterInfo("A", 8, "Accumulator", "Primary 8-bit arithmetic, logical, and I/O data register.", pair = "AF", alternate = "A'"),
        RegisterInfo("F", 8, "Flag Register", "Status register holding CPU condition codes (Sign, Zero, Half-Carry, Parity/Overflow, Add/Sub, Carry).", pair = "AF", alternate = "F'", flagBits = "Bit 7: S (Sign)<br>Bit 6: Z (Zero)<br>Bit 5: Y (Undocumented)<br>Bit 4: H (Half-Carry)<br>Bit 3: X (Undocumented)<br>Bit 2: P/V (Parity / Overflow)<br>Bit 1: N (Add / Subtract)<br>Bit 0: C (Carry)"),
        RegisterInfo("B", 8, "General Register B", "General purpose 8-bit register; functions as loop counter for <code>DJNZ</code> and block I/O instructions.", pair = "BC", alternate = "B'"),
        RegisterInfo("C", 8, "General Register C", "General purpose 8-bit register; specifies 8-bit hardware I/O port address for <code>IN/OUT (C)</code>.", pair = "BC", alternate = "C'"),
        RegisterInfo("D", 8, "General Register D", "General purpose 8-bit register; high byte of destination pointer <code>DE</code>.", pair = "DE", alternate = "D'"),
        RegisterInfo("E", 8, "General Register E", "General purpose 8-bit register; low byte of destination pointer <code>DE</code>.", pair = "DE", alternate = "E'"),
        RegisterInfo("H", 8, "General Register H", "General purpose 8-bit register; high byte of primary memory pointer <code>HL</code>.", pair = "HL", alternate = "H'"),
        RegisterInfo("L", 8, "General Register L", "General purpose 8-bit register; low byte of primary memory pointer <code>HL</code>.", pair = "HL", alternate = "L'"),
        RegisterInfo("AF", 16, "Accumulator and Flags Pair", "16-bit register pair combining Accumulator (A, high byte) and Status Flags (F, low byte). Swapped using <code>EX AF, AF'</code>.", alternate = "AF'"),
        RegisterInfo("BC", 16, "BC Register Pair", "16-bit register pair; commonly used for byte loop counters and block transfer length.", alternate = "BC'"),
        RegisterInfo("DE", 16, "DE Register Pair", "16-bit register pair; default destination pointer for memory block operations (<code>LDI/LDIR</code>).", alternate = "DE'"),
        RegisterInfo("HL", 16, "HL Register Pair", "Primary 16-bit memory pointer and 16-bit arithmetic accumulator (<code>ADD/ADC/SBC HL, ss</code>).", alternate = "HL'"),
        RegisterInfo("SP", 16, "Stack Pointer", "16-bit pointer to the current top of the descending call and data stack in RAM."),
        RegisterInfo("PC", 16, "Program Counter", "16-bit pointer addressing the next machine instruction to be fetched and executed."),
        RegisterInfo("IX", 16, "Index Register X", "16-bit index register allowing indexed memory addressing with signed 8-bit displacement <code>(IX+d)</code>."),
        RegisterInfo("IY", 16, "Index Register Y", "16-bit index register allowing indexed memory addressing with signed 8-bit displacement <code>(IY+d)</code>."),
        RegisterInfo("IXH", 8, "High Byte of Index Register IX", "Undocumented 8-bit register representing high byte of <code>IX</code> (also called <code>XH</code>)."),
        RegisterInfo("IXL", 8, "Low Byte of Index Register IX", "Undocumented 8-bit register representing low byte of <code>IX</code> (also called <code>XL</code>)."),
        RegisterInfo("IYH", 8, "High Byte of Index Register IY", "Undocumented 8-bit register representing high byte of <code>IY</code> (also called <code>YH</code>)."),
        RegisterInfo("IYL", 8, "Low Byte of Index Register IY", "Undocumented 8-bit register representing low byte of <code>IY</code> (also called <code>YL</code>)."),
        RegisterInfo("XH", 8, "High Byte of Index Register IX (Alias)", "Alias for <code>IXH</code>."),
        RegisterInfo("XL", 8, "Low Byte of Index Register IX (Alias)", "Alias for <code>IXL</code>."),
        RegisterInfo("YH", 8, "High Byte of Index Register IY (Alias)", "Alias for <code>IYH</code>."),
        RegisterInfo("YL", 8, "Low Byte of Index Register IY (Alias)", "Alias for <code>IYL</code>."),
        RegisterInfo("I", 8, "Interrupt Vector Base Register", "Holds the upper 8 bits of the 16-bit interrupt vector table address used in Interrupt Mode 2 (<code>IM 2</code>)."),
        RegisterInfo("R", 8, "Memory Refresh Register", "7-bit hardware counter automatically incremented on each instruction fetch to refresh dynamic RAM."),
        RegisterInfo("AF'", 16, "Alternate AF' Register Pair", "Shadow register pair for <code>AF</code>, accessed via <code>EX AF, AF'</code>."),
        RegisterInfo("BC'", 16, "Alternate BC' Register Pair", "Shadow register pair for <code>BC</code>, accessed via <code>EXX</code>."),
        RegisterInfo("DE'", 16, "Alternate DE' Register Pair", "Shadow register pair for <code>DE</code>, accessed via <code>EXX</code>."),
        RegisterInfo("HL'", 16, "Alternate HL' Register Pair", "Shadow register pair for <code>HL</code>, accessed via <code>EXX</code>."),
        RegisterInfo("A'", 8, "Alternate Accumulator A'", "Shadow accumulator."),
        RegisterInfo("F'", 8, "Alternate Flag Register F'", "Shadow flag register."),
        RegisterInfo("B'", 8, "Alternate B' Register", "Shadow B register."),
        RegisterInfo("C'", 8, "Alternate C' Register", "Shadow C register."),
        RegisterInfo("D'", 8, "Alternate D' Register", "Shadow D register."),
        RegisterInfo("E'", 8, "Alternate E' Register", "Shadow E register."),
        RegisterInfo("H'", 8, "Alternate H' Register", "Shadow H register."),
        RegisterInfo("L'", 8, "Alternate L' Register", "Shadow L register.")
    ).associateBy { it.name.uppercase() }
}
