package com.jarvis.ai

import com.jarvis.ai.ui.HomeGreeting
import org.junit.Assert.assertEquals
import org.junit.Test

class HomeGreetingTest {
    @Test
    fun greetingFollowsTimeOfDay() {
        assertEquals("Good morning, Om", HomeGreeting.forHour(8, "Om"))
        assertEquals("Good afternoon, Om", HomeGreeting.forHour(14, "Om"))
        assertEquals("Good evening, Om", HomeGreeting.forHour(19, "Om"))
        assertEquals("Good night, Om", HomeGreeting.forHour(23, "Om"))
        assertEquals("Good night, Om", HomeGreeting.forHour(2, "Om"))
    }
}
