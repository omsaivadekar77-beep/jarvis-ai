package com.jarvis.ai.commands

sealed interface Command {
    data class OpenApp(val target: String) : Command
    data class RunScript(val target: String) : Command
    data class Confirm(val yes: Boolean) : Command
    data object OpenTermux : Command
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
    private val OPEN_EN = Regex("^(?:please )?(?:open|launch|start|run) (?:the |my )?(.+)$")
    private val OPEN_HI = Regex("^(.+?) (?:kholo|khol do|kholiye|खोलो|खोल दो|चालू करो)$")
    private val OPEN_MR = Regex("^(.+?) (?:ughada|ughad|उघडा|उघड|सुरू करा)$")

    private val YES = setOf("yes", "yes please", "confirm", "haan", "haa", "ho", "हाँ", "हां", "हो", "होय")
    private val NO = setOf("no", "cancel", "nahi", "nahin", "नहीं", "नाही", "नको")

    private val SENSITIVE_KEYWORDS = listOf("bank", "pay", "upi", "wallet", "crypto", "binance", "coinbase")

    fun parse(raw: String): Command {
        val text = raw.trim()
            .lowercase()
            .replace(WAKE_WORD, "")
            .trim()
            .trimEnd('.', '!', '?', '।')

        if (text in YES) return Command.Confirm(true)
        if (text in NO) return Command.Confirm(false)

        if (TERMUX_CHECK.matches(text)) return Command.OpenTermux
        TERMUX_RUN_1.matchEntire(text)?.let { return Command.RunScript(it.groupValues[1].trim()) }
        TERMUX_RUN_2.matchEntire(text)?.let { return Command.RunScript(it.groupValues[1].trim()) }
        TERMUX_RUN_3.matchEntire(text)?.let { return Command.RunScript(it.groupValues[1].trim()) }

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
