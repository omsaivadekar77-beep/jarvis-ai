package com.jarvis.ai

import com.jarvis.ai.commands.Command
import com.jarvis.ai.commands.CommandRouter
import org.junit.Assert.assertEquals
import org.junit.Test

class WhoMadeMeTest {
    @Test
    fun whoMadeYouIsRecognised() {
        assertEquals(Command.WhoMadeMe, CommandRouter.parse("Jarvis, who made you?"))
        assertEquals(Command.WhoMadeMe, CommandRouter.parse("who created you"))
    }
}
