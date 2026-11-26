package com.z80asm.plugin.documentation

data class DirectiveInfo(
    val name: String,
    val syntax: String,
    val title: String,
    val description: String,
    val parameters: String? = null,
    val example: String? = null,
    val notes: String? = null
)

object Z80DirectiveDocs {

    fun getHtmlDocumentation(directiveName: String): String? {
        val normalized = directiveName.lowercase().removePrefix(".")
        val info = DIRECTIVES[normalized] ?: return null
        val sb = StringBuilder()

        sb.append("<div class='definition'>")
        sb.append("<pre><b>").append(escapeHtml(info.syntax)).append("</b></pre>")
        sb.append("</div>")

        sb.append("<div class='content'>")
        sb.append("<h2>").append(escapeHtml(info.title)).append("</h2>")
        sb.append("<p>").append(info.description).append("</p>")

        if (!info.parameters.isNullOrEmpty()) {
            sb.append("<h3>Parameters:</h3>")
            sb.append("<p>").append(escapeHtml(info.parameters)).append("</p>")
        }

        if (!info.example.isNullOrEmpty()) {
            sb.append("<h3>Example:</h3>")
            sb.append("<pre><code>").append(escapeHtml(info.example)).append("</code></pre>")
        }

        if (!info.notes.isNullOrEmpty()) {
            sb.append("<h3>Notes:</h3>")
            sb.append("<p>").append(info.notes).append("</p>")
        }

        sb.append("</div>")
        return sb.toString()
    }

    fun getOneLineSummary(directiveName: String): String? {
        val normalized = directiveName.lowercase().removePrefix(".")
        val info = DIRECTIVES[normalized] ?: return null
        return "${info.syntax} - ${info.title}"
    }

    fun hasDirective(directiveName: String): Boolean {
        val normalized = directiveName.lowercase().removePrefix(".")
        return DIRECTIVES.containsKey(normalized)
    }

    fun getAllDirectives(): List<String> = DIRECTIVES.keys.sorted()

    private fun escapeHtml(text: String): String {
        return text.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
    }

    private val DIRECTIVES: Map<String, DirectiveInfo> = listOf(
        DirectiveInfo(
            name = "org",
            syntax = ".org address / org address",
            title = "Set Origin Address",
            description = "Sets the assembler program counter (location counter) to the specified memory address.",
            parameters = "address - Target 16-bit numeric address or expression (e.g., <code>\$8000</code>, <code>32768</code>).",
            example = "    ORG 8000h        ; Assemble succeeding code starting at memory address \$8000\nstart:\n    LD A, 1",
            notes = "Standard directive used to designate starting location of ROM or RAM code blocks."
        ),
        DirectiveInfo(
            name = "db",
            syntax = "db byte, ... / defb byte, ... / .db byte, ...",
            title = "Define Byte(s)",
            description = "Emits one or more raw 8-bit bytes or ASCII characters into the object binary.",
            parameters = "byte - 8-bit numeric literals, characters, or string constants.",
            example = "    DB 12h, 34h, 56h ; Define raw bytes\n    DB \"Hello, Z80!\", 0 ; Null-terminated ASCII string",
            notes = "Equivalent to <code>defb</code> and <code>.db</code>."
        ),
        DirectiveInfo(
            name = "defb",
            syntax = "defb byte, ...",
            title = "Define Byte (DEFB)",
            description = "Standard Z80 assembler directive to emit 8-bit byte values into output memory.",
            parameters = "byte - One or more 8-bit values or string literals.",
            example = "    DEFB 0, 255, 'A'"
        ),
        DirectiveInfo(
            name = "dw",
            syntax = "dw word, ... / defw word, ... / .dw word, ...",
            title = "Define 16-Bit Word(s)",
            description = "Emits one or more 16-bit words (little-endian byte order: low byte first, then high byte) into output memory.",
            parameters = "word - 16-bit address pointers or numeric expressions.",
            example = "    DW 1234h, 5678h  ; Emits bytes: 34h 12h 78h 56h\n    DW isr_handler   ; Address pointer table entry",
            notes = "Equivalent to <code>defw</code> and <code>.dw</code>."
        ),
        DirectiveInfo(
            name = "defw",
            syntax = "defw word, ...",
            title = "Define Word (DEFW)",
            description = "Standard Z80 assembler directive to emit 16-bit words in little-endian order.",
            parameters = "word - One or more 16-bit values or label addresses.",
            example = "    DEFW start_vector, exit_vector"
        ),
        DirectiveInfo(
            name = "ds",
            syntax = "ds count [, fill] / defs count [, fill] / .ds count",
            title = "Define Space / Reserve Storage",
            description = "Reserves a block of <code>count</code> consecutive bytes, optionally filled with <code>fill</code> value (defaults to 0 or uninitialized).",
            parameters = "count - Number of bytes to reserve; fill - Optional byte fill value.",
            example = "    DS 128           ; Reserve 128-byte uninitialized buffer\n    DS 64, 0FFh      ; Reserve 64 bytes initialized to \$FF",
            notes = "Equivalent to <code>defs</code>, <code>space</code>, and <code>.ds</code>."
        ),
        DirectiveInfo(
            name = "defs",
            syntax = "defs count [, fill]",
            title = "Define Storage (DEFS)",
            description = "Reserves a block of storage bytes in the output.",
            example = "    DEFS 256, 0      ; Zero-filled 256-byte buffer"
        ),
        DirectiveInfo(
            name = "defm",
            syntax = "defm \"string\"",
            title = "Define Message (DEFM)",
            description = "Emits an ASCII character string into memory.",
            parameters = "string - Quoted string of characters.",
            example = "    DEFM \"SYSTEM READY\\r\\n\""
        ),
        DirectiveInfo(
            name = "defc",
            syntax = "defc symbol = value",
            title = "Define Constant (DEFC)",
            description = "Defines a symbolic constant assigned to an expression value.",
            example = "    DEFC SCREEN_BASE = 4000h"
        ),
        DirectiveInfo(
            name = "equ",
            syntax = "symbol EQU value",
            title = "Equate Constant Symbol",
            description = "Defines a compile-time numeric constant or alias for an expression or memory address.",
            parameters = "value - Numeric expression or address.",
            example = "VRAM_ADDR  EQU 4000h\nMAX_LIVES  EQU 3",
            notes = "Symbols defined with <code>EQU</code> cannot be redefined in standard assemblers."
        ),
        DirectiveInfo(
            name = "equs",
            syntax = "symbol EQUS \"string\"",
            title = "Equate String Symbol",
            description = "Defines a string macro or symbolic text substitution constant.",
            example = "TITLE_MSG  EQUS \"Galactic Defender\""
        ),
        DirectiveInfo(
            name = "if",
            syntax = "IF condition",
            title = "Conditional Assembly IF",
            description = "Begins a conditional assembly block. Assembles contained source code only if <code>condition</code> evaluates to true (non-zero).",
            parameters = "condition - Evaluated boolean/numeric expression.",
            example = "    IF DEBUG\n        CALL dump_registers\n    ENDIF"
        ),
        DirectiveInfo(
            name = "else",
            syntax = "ELSE",
            title = "Conditional Assembly ELSE",
            description = "Provides alternative assembly branch when the preceding <code>IF</code> condition evaluates to false (zero).",
            example = "    IF FAST_MODE\n        LDIR\n    ELSE\n        CALL slow_copy\n    ENDIF"
        ),
        DirectiveInfo(
            name = "endif",
            syntax = "ENDIF",
            title = "End Conditional Assembly",
            description = "Closes an <code>IF</code> or <code>ELSE</code> conditional assembly block.",
            example = "    ENDIF"
        ),
        DirectiveInfo(
            name = "end",
            syntax = "END [entry_point]",
            title = "End of Assembly Source",
            description = "Terminates assembler source processing. Optionally specifies the program execution entry point address.",
            example = "    END start"
        ),
        DirectiveInfo(
            name = "macro",
            syntax = "name MACRO [param1, ...]",
            title = "Macro Definition",
            description = "Defines a reusable code macro parameterized with arguments.",
            example = "PUSH_ALL MACRO\n    PUSH AF\n    PUSH BC\n    PUSH DE\n    PUSH HL\nENDM"
        ),
        DirectiveInfo(
            name = "endm",
            syntax = "ENDM",
            title = "End Macro Definition",
            description = "Terminates a macro definition block.",
            example = "    ENDM"
        ),
        DirectiveInfo(
            name = "include",
            syntax = "INCLUDE \"filename\"",
            title = "Include Source File",
            description = "Includes and assembles external Z80 assembly source file contents at the current position.",
            parameters = "filename - Relative or absolute file path.",
            example = "    INCLUDE \"hardware.inc\""
        ),
        DirectiveInfo(
            name = "incbin",
            syntax = "INCBIN \"filename\" [, offset [, length]]",
            title = "Include Raw Binary File",
            description = "Embeds raw binary data directly into the assembled output binary without assembling.",
            parameters = "filename - File path of raw binary asset (sprites, sounds, graphics, etc.).",
            example = "    INCBIN \"graphics.bin\""
        ),
        DirectiveInfo(
            name = "align",
            syntax = "ALIGN boundary [, fill]",
            title = "Align Memory Boundary",
            description = "Pads the current memory location counter to the next multiple of <code>boundary</code> bytes (e.g. 256 for page alignment).",
            parameters = "boundary - Power of 2 byte alignment boundary (e.g., 2, 4, 256).",
            example = "    ALIGN 256        ; Align to 256-byte page boundary\nlookup_table:\n    DB 0, 1, 4, 9, 16"
        ),
        DirectiveInfo(
            name = "assert",
            syntax = "ASSERT condition [, \"message\"]",
            title = "Assembly Assertion",
            description = "Validates a compile-time assertion. Emits an error if <code>condition</code> is zero.",
            example = "    ASSERT \$ <= 0FFFFh, \"Code overflowed 64KB address space!\""
        ),
        DirectiveInfo(
            name = "section",
            syntax = "SECTION name [, type] / .section name",
            title = "Declare Section",
            description = "Places subsequent code and data definitions into a named linker section or bank.",
            example = "    SECTION \"ROM0\", ROM0\n    SECTION \"WRAM0\", WRAM0"
        ),
        DirectiveInfo(
            name = "public",
            syntax = "PUBLIC symbol / GLOBAL symbol / EXPORT symbol",
            title = "Export Public Symbol",
            description = "Declares a label or constant accessible to other modules during linking.",
            example = "    PUBLIC main_entry"
        ),
        DirectiveInfo(
            name = "extern",
            syntax = "EXTERN symbol / IMPORT symbol",
            title = "Import External Symbol",
            description = "Declares an unresolved symbol defined in another compilation unit.",
            example = "    EXTERN bios_putchar"
        )
    ).associateBy { it.name.lowercase() }
}
