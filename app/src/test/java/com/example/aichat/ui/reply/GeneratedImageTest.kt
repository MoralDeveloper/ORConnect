package com.example.aichat.ui.reply

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GeneratedImageTest {

    @Test
    fun aBase64ImageUrlIsAValidBlock() {
        assertEquals(
            GeneratedImage("data:image/jpeg;base64,QUJD"),
            parseGeneratedImage("""{"url":"data:image/jpeg;base64,QUJD"}"""),
        )
    }

    @Test
    fun anUrlThatIsNotABase64ImageIsNotAValidBlock() {
        assertNull(parseGeneratedImage("""{"url":"https://a.example/cat.png"}"""))
        assertNull(parseGeneratedImage("""{"url":"data:text/plain;base64,QUJD"}"""))
        assertNull(parseGeneratedImage("""{"url":"data:image/png,QUJD"}"""))
        assertNull(parseGeneratedImage("not json"))
    }

    @Test
    fun thePayloadIsTheTextAfterTheBase64Marker() {
        assertEquals("QUJD", GeneratedImage("data:image/png;base64,QUJD").base64Payload())
    }

    @Test
    fun theBlockIsRemovedFromTextThatIsReplayedButTheTextAroundItIsKept() {
        val text = "Here:\n\n```generated-image\n{\"url\":\"data:image/png;base64,QUJD\"}\n```\n\nDone."

        assertEquals("Here:\n\nDone.", withoutGeneratedImages(text))
    }

    @Test
    fun otherBlocksAreNotRemovedFromReplayedText() {
        val text = "Listed:\n\n```shell-command\n{\"commands\":[\"ls\"]}\n```\n\nDone."

        assertEquals(text, withoutGeneratedImages(text))
    }

    @Test
    fun aFragmentThatIsExactlyOneImageBlockGivesItsImage() {
        val fragment = "\n\n```generated-image\n{\"url\":\"data:image/png;base64,QUJD\"}\n```\n\n"

        assertEquals(GeneratedImage("data:image/png;base64,QUJD"), generatedImageOfBlock(fragment))
    }

    @Test
    fun aFragmentThatIsNotExactlyOneImageBlockGivesNoImage() {
        val withText = "Here:\n\n```generated-image\n{\"url\":\"data:image/png;base64,QUJD\"}\n```\n\n"
        val notBase64 = "\n\n```generated-image\n{\"url\":\"https://a.example/cat.png\"}\n```\n\n"

        assertNull(generatedImageOfBlock("Hello"))
        assertNull(generatedImageOfBlock(withText))
        assertNull(generatedImageOfBlock(notBase64))
    }
}
