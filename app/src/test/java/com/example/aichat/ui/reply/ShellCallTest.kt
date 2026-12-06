package com.example.aichat.ui.reply

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ShellCallTest {

    @Test
    fun commandsAreJoinedOnOneLineInTheOrderTheyRan() {
        assertEquals(
            "which git curl wget; echo '---'; timeout 60 git clone --depth 1 https://a.example/r",
            ShellCall(listOf("which git curl wget", "echo '---'", "timeout 60 git clone --depth 1 https://a.example/r"))
                .commandLine(),
        )
    }

    @Test
    fun aMultiLineCommandIsOneLineWithItsWhitespaceCollapsed() {
        assertEquals(
            "cat <<EOF > a.txt echo done",
            ShellCall(listOf("  cat <<EOF >  a.txt\n\n  echo done  ")).commandLine(),
        )
    }

    @Test
    fun aBlockWithCommandsIsParsed() {
        assertEquals(ShellCall(listOf("ls")), parseShellCall("""{"commands":["ls"]}"""))
    }

    @Test
    fun aBlockWithoutCommandsOrInvalidJsonIsNotParsed() {
        assertNull(parseShellCall("""{"commands":[]}"""))
        assertNull(parseShellCall("""{"query":"ls"}"""))
        assertNull(parseShellCall("not json"))
    }
}
