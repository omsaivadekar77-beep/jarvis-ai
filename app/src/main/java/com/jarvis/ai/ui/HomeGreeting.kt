package com.jarvis.ai.ui

object HomeGreeting {
    fun forHour(hour: Int, name: String): String = when (hour) {
        in 5..11 -> "Good morning, $name"
        in 12..16 -> "Good afternoon, $name"
        in 17..20 -> "Good evening, $name"
        else -> "Good night, $name"
    }
}
