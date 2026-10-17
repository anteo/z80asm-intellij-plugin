package com.z80asm.plugin

import com.intellij.lang.Commenter

object Z80Commenter : Commenter {

    override fun getLineCommentPrefix(): String? = ";"

    override fun getBlockCommentPrefix(): String? = "/*"

    override fun getBlockCommentSuffix(): String? = "*/"

    override fun getCommentedBlockCommentPrefix(): String? = " * "

    override fun getCommentedBlockCommentSuffix(): String? = null
}
