package dev.djabari.growingexpensetracker.nano

import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TrialTest {
    private val today = LocalDate.parse("2026-12-26")

    @Test
    fun `the rules read every line they are made for`() {
        val rules = Trial.rules(today)
        assertEquals(emptyList(), Trial.everyday.filterNot { it.isRight(rules.read(it.text), today) }.map { it.text })
        println("Hard lines the rules read: " + Trial.hard.filter { it.isRight(rules.read(it.text), today) }.map { it.text })
    }

    @Test
    fun `an answer is found in what the model writes around it`() {
        val line = Trial.hard.first()
        val good = """```json
            [{"amount": 120000, "direction": "expense", "notes": "three lunches", "kind": null, "confidence": 1}]
            ```"""
        assertTrue(line.isRight(NanoLineReader.parse(good), today))
        assertTrue(!line.isRight(NanoLineReader.parse(good.replace("120000", "40000")), today))
        assertEquals(emptyList(), NanoLineReader.parse("[]"))
        listOf("", "I can't", "[{\"amount\":", "][", "[{\"direction\":\"expense\"}]").forEach { assertNull(NanoLineReader.parse(it), it) }
    }

    @Test
    fun `the instructions hold none of the lines`() {
        (Trial.everyday + Trial.hard).forEach { assertTrue(it.text !in NanoLineReader.RULES, it.text) }
    }
}
