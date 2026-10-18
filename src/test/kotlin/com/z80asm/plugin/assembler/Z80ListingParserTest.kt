package com.z80asm.plugin.assembler

import org.junit.Assert.*
import org.junit.Test

class Z80ListingParserTest {

    @Test
    fun testParseSimpleListing() {
        val listing = """
            # File test.asm
            0000			    org $8000 
            8000			start: 
            8000 3e 05		    ld a, 5 
            8002 21 0c 80		    ld hl, message 
            8005 01 34 12		    ld bc, $1234 
            8008 cd 12 80		    call print 
            800b c9			    ret 
            800c			message: 
            800c .. 00		    defb "Hello", 0 
            8012			print: 
            8012 c9			    ret 
            # End of file test.asm
            8013
        """.trimIndent()

        val parsed = Z80ListingParser.parseListing(listing, "test.asm")

        assertEquals(11, parsed.size)
        // Line 0: org $8000 (no instruction bytes)
        assertEquals("", parsed[0]?.hexBytes)
        assertEquals(0x0000, parsed[0]?.address)

        // Line 1: start: (label, no bytes)
        assertEquals("", parsed[1]?.hexBytes)
        assertEquals(0x8000, parsed[1]?.address)

        // Line 2: ld a, 5
        assertEquals("3E 05", parsed[2]?.hexBytes)
        assertEquals(0x8000, parsed[2]?.address)

        // Line 3: ld hl, message
        assertEquals("21 0C 80", parsed[3]?.hexBytes)
        assertEquals(0x8002, parsed[3]?.address)

        // Line 4: ld bc, $1234
        assertEquals("01 34 12", parsed[4]?.hexBytes)
        assertEquals(0x8005, parsed[4]?.address)

        // Line 5: call print
        assertEquals("CD 12 80", parsed[5]?.hexBytes)
        assertEquals(0x8008, parsed[5]?.address)

        // Line 6: ret
        assertEquals("C9", parsed[6]?.hexBytes)
        assertEquals(0x800B, parsed[6]?.address)

        // Line 7: message:
        assertEquals("", parsed[7]?.hexBytes)

        // Line 8: defb "Hello", 0
        assertEquals(".. 00", parsed[8]?.hexBytes)

        // Line 9: print:
        assertEquals("", parsed[9]?.hexBytes)

        // Line 10: ret
        assertEquals("C9", parsed[10]?.hexBytes)
    }

    @Test
    fun testParseNestedIncludes() {
        val listing = """
            # File top.asm
            0000			    org $1000 
            1000 3e 00		    ld a, 0 
            1002			    include "mid.asm" 
            1002 06 01		    ld b, 1 
            1004			    include "inner.asm" 
            1004 00			    nop 
            # End of file inner.asm
            1005 0e 02		    ld c, 2 
            # End of file mid.asm
            1007 c9			    ret 
            # End of file top.asm
            1008
        """.trimIndent()

        val topParsed = Z80ListingParser.parseListing(listing, "top.asm")
        assertEquals(4, topParsed.size)
        assertEquals("", topParsed[0]?.hexBytes) // org $1000
        assertEquals("3E 00", topParsed[1]?.hexBytes) // ld a, 0
        assertEquals("", topParsed[2]?.hexBytes) // include "mid.asm"
        assertEquals("C9", topParsed[3]?.hexBytes) // ret

        val midParsed = Z80ListingParser.parseListing(listing, "mid.asm")
        assertEquals(3, midParsed.size)
        assertEquals("06 01", midParsed[0]?.hexBytes) // ld b, 1
        assertEquals("", midParsed[1]?.hexBytes) // include "inner.asm"
        assertEquals("0E 02", midParsed[2]?.hexBytes) // ld c, 2

        val innerParsed = Z80ListingParser.parseListing(listing, "inner.asm")
        assertEquals(1, innerParsed.size)
        assertEquals("00", innerParsed[0]?.hexBytes) // nop
    }

    @Test
    fun testParseMultiFileListingMap() {
        val listing = """
            # File /path/to/main.asm
            0000			    org $8000 
            8000			    include "defs.inc" 
            8000			CONST_VAL: equ $42 
            # End of file defs.inc
            8000			start: 
            8000 cd 04 80		    call my_sub 
            8003 c9			    ret 
            8004			    include "subroutine.asm" 
            8004			my_sub: 
            8004 3e 42		    ld a, CONST_VAL 
            8006 c9			    ret 
            # End of file subroutine.asm
            # End of file /path/to/main.asm
        """.trimIndent()

        val multiMap = Z80ListingParser.parseListingMultiFile(listing, "main.asm")
        assertTrue(multiMap.containsKey("/path/to/main.asm"))
        assertTrue(multiMap.containsKey("defs.inc"))
        assertTrue(multiMap.containsKey("subroutine.asm"))

        val mainLines = multiMap["/path/to/main.asm"]!!
        assertEquals(6, mainLines.size)
        assertEquals("CD 04 80", mainLines[3]?.hexBytes)
        assertEquals("C9", mainLines[4]?.hexBytes)

        val defsLines = multiMap["defs.inc"]!!
        assertEquals(1, defsLines.size)
        assertEquals(0x8000, defsLines[0]?.address)

        val subLines = multiMap["subroutine.asm"]!!
        assertEquals(3, subLines.size)
        assertEquals("3E 42", subLines[1]?.hexBytes)
        assertEquals("C9", subLines[2]?.hexBytes)
    }

    @Test
    fun testEmptyOrInvalidListing() {
        val result = Z80ListingParser.parseListing("", "test.asm")
        assertTrue(result.isEmpty())

        val errListing = """
            test.asm:3: error: command or comment expected
            *** 1 errors found ***
        """.trimIndent()
        val errResult = Z80ListingParser.parseListing(errListing, "test.asm")
        assertTrue(errResult.isEmpty())
    }
}
