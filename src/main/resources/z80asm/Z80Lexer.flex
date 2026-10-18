package com.z80asm.plugin.lexer

%%

%class Z80Lexer
%unicode
%function yylex
%implements com.intellij.lexer.FlexBase

%{
    private IElementType TokenType(int type) {
        switch (type) {
            case 1: return com.z80asm.plugin.psi.Z80Tokens.KEYWORD;
            case 2: return com.z80asm.plugin.psi.Z80Tokens.INSTRUCTION;
            case 3: return com.z80asm.plugin.psi.Z80Tokens.REGISTER;
            case 4: return com.z80asm.plugin.psi.Z80Tokens.LABEL;
            case 5: return com.z80asm.plugin.psi.Z80Tokens.NUMBER;
            case 6: return com.z80asm.plugin.psi.Z80Tokens.STRING;
            case 7: return com.z80asm.plugin.psi.Z80Tokens.CHARACTER;
            case 8: return com.z80asm.plugin.psi.Z80Tokens.DIRECTIVE;
            case 9: return com.z80asm.plugin.psi.Z80Tokens.COMMENT;
            case 10: return com.z80asm.plugin.psi.Z80Tokens.BLOCK_COMMENT;
            case 11: return com.z80asm.plugin.psi.Z80Tokens.IDENTIFIER;
            case 12: return com.z80asm.plugin.psi.Z80Tokens.OPERATOR;
            case 13: return com.z80asm.plugin.psi.Z80Tokens.DELIMITER;
            default: return com.intellij.core.CoreTokenTypes.BAD;
        }
    }
%}

Letter = [A-Za-z_]
Digit = [0-9]
HexDigit = [0-9A-Fa-f]
Whitespace = [ \t\f]
LineComment = ";" [^\r\n\f]*
BlockCommentStart = "/*"
BlockCommentEnd = "*/"
BlockComment = {BlockCommentStart} [^*] {BlockCommentEnd} | {BlockCommentStart} "*" {BlockCommentEnd}

Z80Instruction = LD | ADD | ADC | SUB | SBC | AND | XOR | OR | CP |
                 INC | DEC | DAA | CPL | SCF | CCF |
                 RLCA | RRCA | RLA | RRA |
                 RL | RR | RLC | RRC | SLA | SRA | SRL |
                 JP | JR | CALL | RET | RST |
                 PUSH | POP | EX | EXX |
                 NOP | HALT | STOP | DI | EI | IM |
                 OTIR | OTDR | INIR | INDR |
                 OUTI | OUTD | INI | IND |
                 LDI | LDIR | LDD | LDDR |
                 CPI | CPIR | CPD | CPDR |
                 DJNZ | NEG | RETI | RETN | RLD | RRD |
                 BIT | SET | RES |
                 IN | OUT |
                 CB

Z80Directive = org | db | dw | ds | defb | defw | defm | defc |
               block | endblock | if | else | endif | equ | equs |
               assert | fail | macro | endm | repeat | endrep |
               include | global | section | endsect | end |
               align | space | times | while | endwhile |
               export | import | public | readonly | readwrite

Z80Register = A | B | C | D | E | H | L | F |
             AF | AF\' | BC | BC\' | DE | DE\' | HL | HL\' |
             SP | PC | I | R | IX | IY |
             IXH | IXL | IYH | IYL |
             A\' | B\' | C\' | D\' | E\' | H\' | L\' | F\'

%%

<YYINITIAL> {
    {BlockComment}               { return TokenType(10); }
    {LineComment}                { return TokenType(9); }
    \" ([^\n\\\"]* | \\. )* \"   { return TokenType(6); }
    \' ([^\n\\\']* | \\. )* \'   { return TokenType(7); }
    "$" {HexDigit}+              { return TokenType(5); }
    "0x" {HexDigit}+             { return TokenType(5); }
    "0X" {HexDigit}+             { return TokenType(5); }
    "%" {Digit}+                 { return TokenType(5); }
    "0b" {Digit}+                { return TokenType(5); }
    "0B" {Digit}+                { return TokenType(5); }
    {Digit}+                     { return TokenType(5); }
    {Letter} ({Letter}|{Digit})* ":" { return TokenType(4); }
    "." ({Letter}+)              { return TokenType(8); }
    {Z80Instruction}             { return TokenType(2); }
    {Z80Directive}               { return TokenType(8); }
    {Z80Register}                { return TokenType(3); }
    "+" | "-" | "*" | "/" | "=" | "<" | ">" | "!" | "~" | "^" | "&" | "|" | "#" { return TokenType(12); }
    "," | "(" | ")" | "[" | "]" | "{" | "}" { return TokenType(13); }
    {Letter} ({Letter}|{Digit})* { return TokenType(11); }
    {Whitespace}+                { /* skip */ }
    "\r\n" | "\n" | "\f"         { /* skip */ }
    .                            { return com.intellij.core.CoreTokenTypes.BAD; }
}
