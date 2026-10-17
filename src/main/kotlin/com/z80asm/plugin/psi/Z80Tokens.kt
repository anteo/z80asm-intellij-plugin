package com.z80asm.plugin.psi

import com.z80asm.plugin.Z80Language

object Z80Tokens {

    @JvmField val KEYWORD = Z80TokenFactory.createToken("KEYWORD")
    @JvmField val INSTRUCTION = Z80TokenFactory.createToken("INSTRUCTION")
    @JvmField val REGISTER = Z80TokenFactory.createToken("REGISTER")
    @JvmField val LABEL = Z80TokenFactory.createToken("LABEL")
    @JvmField val NUMBER = Z80TokenFactory.createToken("NUMBER")
    @JvmField val STRING = Z80TokenFactory.createToken("STRING")
    @JvmField val CHARACTER = Z80TokenFactory.createToken("CHARACTER")
    @JvmField val DIRECTIVE = Z80TokenFactory.createToken("DIRECTIVE")
    @JvmField val COMMENT = Z80TokenFactory.createToken("COMMENT")
    @JvmField val BLOCK_COMMENT = Z80TokenFactory.createToken("BLOCK_COMMENT")
    @JvmField val IDENTIFIER = Z80TokenFactory.createToken("IDENTIFIER")
    @JvmField val OPERATOR = Z80TokenFactory.createToken("OPERATOR")
    @JvmField val DELIMITER = Z80TokenFactory.createToken("DELIMITER")
    @JvmField val WHITESPACE = Z80TokenFactory.createToken("WHITESPACE")
    @JvmField val NEWLINE = Z80TokenFactory.createToken("NEWLINE")
    @JvmField val ERROR = Z80TokenFactory.createToken("ERROR")
}
