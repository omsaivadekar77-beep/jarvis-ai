package com.jarvis.ai

import com.jarvis.ai.commands.Command
import com.jarvis.ai.commands.CommandRouter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CommandRouterTest {

    @Test
    fun wakeWordAndPunctuationAreIgnored() {
        assertEquals(Command.OpenApp("youtube"), CommandRouter.parse("Jarvis, open YouTube."))
    }

    @Test
    fun openMyCalculator() {
        assertEquals(Command.OpenApp("calculator"), CommandRouter.parse("open my calculator"))
    }

    @Test
    fun hindiOpenPhrase() {
        assertEquals(Command.OpenApp("chrome"), CommandRouter.parse("chrome kholo"))
    }

    @Test
    fun marathiOpenPhrase() {
        assertEquals(Command.OpenApp("chrome"), CommandRouter.parse("chrome ughada"))
    }

    @Test
    fun runApprovedScriptByName() {
        assertEquals(Command.RunScript("status"), CommandRouter.parse("run status"))
    }

    @Test
    fun termusScriptPhrase() {
        assertEquals(Command.RunScript("storage"), CommandRouter.parse("termux storage"))
    }

    @Test
    fun checkTermuxOpensScreen() {
        assertEquals(Command.OpenTermux, CommandRouter.parse("check termux"))
    }

    @Test
    fun createAppBecomesBuildRequest() {
        assertTrue(CommandRouter.parse("create a calculator app") is Command.BuildApp)
    }

    @Test
    fun ordinaryQuestionIsNotBuildRequest() {
        assertEquals(Command.None, CommandRouter.parse("make a list of countries"))
    }

    @Test
    fun rememberPhrase() {
        assertEquals(
            Command.Remember("my exam is on monday"),
            CommandRouter.parse("Jarvis, remember that my exam is on Monday")
        )
    }

    @Test
    fun yesAndNo() {
        assertEquals(Command.Confirm(true), CommandRouter.parse("yes"))
        assertEquals(Command.Confirm(false), CommandRouter.parse("no"))
    }

    @Test
    fun paymentAppsAreSensitive() {
        assertTrue(CommandRouter.isSensitive("Google Pay"))
        assertTrue(CommandRouter.isSensitive("PhonePe"))
        assertFalse(CommandRouter.isSensitive("YouTube"))
    }
}
