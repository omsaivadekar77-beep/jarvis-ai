package com.jarvis.ai.commands

import com.jarvis.ai.termux.TermuxScripts

sealed interface Command {
    data class OpenApp(val target: String) : Command
    data class RunScript(val target: String) : Command
    data class BuildApp(val request: String) : Command
    data class Remember(val text: String) : Command
    data class Confirm(val yes: Boolean) : Command
    data object OpenTermux : Command
    data object OpenBuilder : Command
    data object OpenMemory : Command
    data object WhoMadeMe : Command
    data object None : Command
}

/**
 * Recognises local commands before anything is sent to Gemini.
 * Supports English, Hindi and Marathi phrasing for "open <app>".
 */
object CommandRouter {

    private val WAKE_WORD = Regex("^(hey |ok |okay )?jarvis[,.!\\s]+")
    private val TERMUX_CHECK = Regex("^(?:check|test) termux(?: connection| status)?$")
    private val TERMUX_RUN_1 = Regex("^(?:run|execute|start) (?:the )?termux (?:script )?(.+)$")
    private val TERMUX_RUN_2 = Regex("^(?:run|execute) (?:the )?script (.+)$")
    private val TERMUX_RUN_3 = Regex("^termux (.+)$")
    private val OPEN_BUILDER = Regex("^(?:open|show) (?:the )?(?:app )?builder$")
    private val OPEN_MEMORY = Regex("^(?:open|show) (?:my )?(?:memory|notes)$|^what do you remember$")
    private val WHO_MADE = Regex("^who (?:made|created|built|developed|designed|owns?) (?:you|jarvis)$|^who (?:is )?your (?:creator|maker|developer|owner)$")
    private val REMEMBER = Regex("^(?:remember|note) (?:that )?(.+)$")
    private val BUILD_APP = Regex("^(?:create|build|make|generate|develop) (?:me )?(?:a |an |the |some )?(.+)$")
    private val RUN_VERB = Regex("^(?:run|execute) (.+)$")
    private val OPEN_EN = Regex("^(?:please )?(?:open|launch|start|run) (?:the |my )?(.+)$")
    private val OPEN_HI = Regex("^(.+?) (?:kholo|khol do|kholiye|खोलो|खोल दो|चालू करो)$")
    private val OPEN_MR = Regex("^(.+?) (?:ughada|ughad|उघडा|उघड|सुरू करा)$")

    private val APP_WORDS = listOf(
        "app", "application", "website", "web page", "webpage", "game",
        "program", "tool", "calculator", "project", "page"
    )

    private val YES = setOf("yes", "yes please", "confirm", "haan", "haa", "ho", "हाँ", "हां", "हो", "होय")
    private val NO = setOf("no", "cancel", "nahi", "nahin", "नहीं", "नाही", "नको")

    private val SENSITIVE_KEYWORDS = listOf("bank", "pay", "upi", "wallet", "phonepe", "paytm", "gpay", "crypto", "binance", "coinbase")

    fun parse(raw: String): Command {
        val text = raw.trim()
            .lowercase()
            .replace(WAKE_WORD, "")
            .trim()
            .trimEnd('.', '!', '?', '।')

        if (text in YES) return Command.Confirm(true)
        if (text in NO) return Command.Confirm(false)

        if (TERMUX_CHECK.matches(text)) return Command.OpenTermux
        if (OPEN_BUILDER.matches(text)) return Command.OpenBuilder
        if (OPEN_MEMORY.matches(text)) return Command.OpenMemory
        if (WHO_MADE.matches(text)) return Command.WhoMadeMe
        TERMUX_RUN_1.matchEntire(text)?.let { return Command.RunScript(it.groupValues[1].trim()) }
        TERMUX_RUN_2.matchEntire(text)?.let { return Command.RunScript(it.groupValues[1].trim()) }
        TERMUX_RUN_3.matchEntire(text)?.let { return Command.RunScript(it.groupValues[1].trim()) }

        REMEMBER.matchEntire(text)?.let { return Command.Remember(it.groupValues[1].trim()) }

        BUILD_APP.matchEntire(text)?.let { match ->
            val wanted = match.groupValues[1]
            if (APP_WORDS.any { wanted.contains(it) }) return Command.BuildApp(text)
        }

        RUN_VERB.matchEntire(text)?.let { match ->
            val target = match.groupValues[1].trim()
            if (TermuxScripts.find(target) != null) return Command.RunScript(target)
        }
        OPEN_EN.matchEntire(text)?.let { return Command.OpenApp(it.groupValues[1].trim()) }
        OPEN_HI.matchEntire(text)?.let { return Command.OpenApp(it.groupValues[1].trim()) }
        OPEN_MR.matchEntire(text)?.let { return Command.OpenApp(it.groupValues[1].trim()) }
        return Command.None
    }

    /** Apps touching money or crypto always need a yes/no before opening. */
    fun isSensitive(appLabel: String): Boolean {
        val label = appLabel.lowercase()
        return SENSITIVE_KEYWORDS.any { label.contains(it) }
    }
}
