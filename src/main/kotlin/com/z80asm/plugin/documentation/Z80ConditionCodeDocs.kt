package com.z80asm.plugin.documentation

data class ConditionCodeInfo(
    val code: String,
    val flagTest: String,
    val title: String,
    val description: String,
    val example: String? = null
)

object Z80ConditionCodeDocs {

    fun getHtmlDocumentation(code: String): String? {
        val info = CONDITION_CODES[code.uppercase()] ?: return null
        val sb = StringBuilder()

        sb.append("<div class='definition'>")
        sb.append("<pre><b>").append(info.code).append("</b> Condition Code (").append(escapeHtml(info.flagTest)).append(")</pre>")
        sb.append("</div>")

        sb.append("<div class='content'>")
        sb.append("<p><b>").append(escapeHtml(info.title)).append("</b></p>")
        sb.append("<p>").append(info.description).append("</p>")
        sb.append("<p><b>Condition Test:</b> <code>").append(escapeHtml(info.flagTest)).append("</code></p>")

        if (!info.example.isNullOrEmpty()) {
            sb.append("<p><b>Example:</b></p>")
            sb.append("<pre><code>").append(escapeHtml(info.example)).append("</code></pre>")
        }

        sb.append("</div>")
        return sb.toString()
    }

    fun getOneLineSummary(code: String): String? {
        val info = CONDITION_CODES[code.uppercase()] ?: return null
        return "${info.code} (${info.flagTest}) - ${info.title}"
    }

    fun hasConditionCode(code: String): Boolean = CONDITION_CODES.containsKey(code.uppercase())

    fun getAllConditionCodes(): List<String> = CONDITION_CODES.keys.sorted()

    private fun escapeHtml(text: String): String {
        return text.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
    }

    private val CONDITION_CODES: Map<String, ConditionCodeInfo> = listOf(
        ConditionCodeInfo("NZ", "Z = 0", "Non-Zero", "Condition is met if the Zero flag is 0 (result was not zero). Used in <code>JP</code>, <code>JR</code>, <code>CALL</code>, <code>RET</code>.", "    JR NZ, loop"),
        ConditionCodeInfo("Z", "Z = 1", "Zero", "Condition is met if the Zero flag is 1 (result was zero / equality). Used in <code>JP</code>, <code>JR</code>, <code>CALL</code>, <code>RET</code>.", "    JP Z, exit"),
        ConditionCodeInfo("NC", "C = 0", "No Carry", "Condition is met if the Carry flag is 0. Used in <code>JP</code>, <code>JR</code>, <code>CALL</code>, <code>RET</code>.", "    JR NC, no_overflow"),
        ConditionCodeInfo("C", "C = 1", "Carry", "Condition is met if the Carry flag is 1 (carry generated / borrow occurred). Used in <code>JP</code>, <code>JR</code>, <code>CALL</code>, <code>RET</code>.", "    RET C"),
        ConditionCodeInfo("PO", "P/V = 0", "Parity Odd / No Overflow", "Condition is met if the P/V flag is 0 (odd parity or no two's complement overflow). Used in <code>JP</code>, <code>CALL</code>, <code>RET</code>.", "    JP PO, is_odd"),
        ConditionCodeInfo("PE", "P/V = 1", "Parity Even / Overflow", "Condition is met if the P/V flag is 1 (even parity or two's complement overflow). Used in <code>JP</code>, <code>CALL</code>, <code>RET</code>.", "    CALL PE, handle_overflow"),
        ConditionCodeInfo("P", "S = 0", "Positive / Sign Positive", "Condition is met if the Sign flag S is 0 (most significant bit is 0, number is positive or zero). Used in <code>JP</code>, <code>CALL</code>, <code>RET</code>.", "    JP P, is_positive"),
        ConditionCodeInfo("M", "S = 1", "Minus / Sign Negative", "Condition is met if the Sign flag S is 1 (most significant bit is 1, number is negative). Used in <code>JP</code>, <code>CALL</code>, <code>RET</code>.", "    RET M")
    ).associateBy { it.code.uppercase() }
}
