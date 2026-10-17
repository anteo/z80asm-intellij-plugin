package com.z80asm.plugin.lexer;

import com.intellij.lexer.FlexAdapter;

public class Z80LexerAdapter extends FlexAdapter {
    public Z80LexerAdapter() {
        super(new Z80Lexer((java.io.Reader) null));
    }
}
