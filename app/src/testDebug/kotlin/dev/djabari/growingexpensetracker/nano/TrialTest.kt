package dev.djabari.growingexpensetracker.nano

import calculation.Direction
import calculation.Kind
import dev.djabari.growingexpensetracker.entry.SpokenTransaction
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
        val first = "```json\n[{\"amount\": 120000, \"direction\": \"expense\", \"notes\": \"three lunches\", \"kind\": null, \"confidence\": 1}]\n```"
        val better = "```json\n[{\"amount\": 120000, \"type\": \"expense\", \"notes\": \"three lunches\", \"days_ago\": 0, \"from\": null}]\n```"
        for ((instructions, good) in listOf(FirstInstructions to first, BetterInstructions to better)) {
            assertTrue(line.isRight(instructions.parse(good, today), today))
            assertTrue(!line.isRight(instructions.parse(good.replace("120000", "40000"), today), today))
            assertEquals(emptyList(), instructions.parse("[]", today))
            listOf("", "I can't", "[{\"amount\":", "][", "[{\"type\":\"expense\"}]", "[{\"amount\":1,\"type\":\"gift\"}]").forEach { assertNull(instructions.parse(it, today), it) }
        }
    }

    @Test
    fun `days and types are turned into what the app knows`() {
        val read = BetterInstructions.parse("[{\"amount\":30000,\"type\":\"borrowed\",\"days_ago\":2,\"person\":\"Tono\"},{\"amount\":5000,\"type\":\"transfer\",\"from\":\"bca\",\"to\":\"dana\"}]", today)!!
        assertEquals(listOf(Direction.INCOME to Kind.BORROWED, Direction.TRANSFER to Kind.DEFAULT), read.map { it.direction to it.kind })
        assertEquals(listOf("2026-12-24", null), read.map { it.date })
        assertEquals(listOf("bca") to listOf("dana"), read[1].sourceGuesses to read[1].toSourceGuesses)
    }

    @Test
    fun `every example in the instructions can be read`() {
        val examples = BetterInstructions.rules.lines().filter { it.startsWith("JSON: ") }
        assertEquals(10, examples.size)
        examples.forEach { assertTrue(!BetterInstructions.parse(it, today).isNullOrEmpty(), it) }
    }

    @Test
    fun `the instructions hold none of the lines`() {
        listOf(FirstInstructions, BetterInstructions).forEach { all -> (Trial.everyday + Trial.hard + Trial.fresh).forEach { assertTrue(it.text !in all.rules, it.text) } }
    }

    /** What the rules add must not spoil what Nano got right. */
    @Test
    fun `a right answer stays right together with the rules`() {
        val rules = Trial.rules(today)
        val spoiled = (Trial.everyday + Trial.hard + Trial.fresh).filterNot { line ->
            val right = line.expected.map { SpokenTransaction(it.amount.toString(), it.direction, it.kind, date = today.minusDays(it.daysAgo).toString().takeIf { _ -> it.daysAgo > 0 }) }
            line.isRight(together(line.text, rules.read(line.text), right), today)
        }
        assertEquals(emptyList(), spoiled.map { it.text })
        println("Fresh lines the rules read: " + Trial.fresh.filter { it.isRight(rules.read(it.text), today) }.map { it.text })
    }

    /** What Nano got wrong on a Galaxy S26. Everything else was right. */
    private val wrong = mapOf(
        "gaji 15jt ke bca" to """[{"amount":15000000,"type":"transfer","from":"gaji","to":"bca"}]""",
        "pinjam 100rb dari Rani" to """[{"amount":100000,"type":"lent","person":"Rani"}]""",
        "isi bensin full 75rb, parkirnya 2rb" to """[{"amount":77000,"type":"expense","notes":"isi bensin"},{"amount":20000,"type":"expense","notes":"parkir"}]""",
        "uang tiket kereta 135.500 udah balik ke rekening" to """[{"amount":135500,"type":"transfer","notes":"uang tiket kereta"}]""",
        "Rani belum balikin 80rb yang aku pinjamkan kemarin" to """[{"amount":80000,"type":"lent","person":"Rani"}]""",
        "wingi tuku bakso 15ewu" to """[{"amount":150000,"type":"expense","notes":"bakso"}]""",
        "makan bakso dua mangkok 40rb" to """[{"amount":8000,"type":"expense","notes":"makan bakso"}]""",
        "paket data 3 bulan 150rb" to """[{"amount":150000,"type":"subscription","notes":"paket data 3 bulan"}]""",
        "nonton 100rb, popcorn 45rb, parkir 5rb" to """[{"amount":14500,"type":"expense","notes":"nonton popcorn parkir"}]""",
    )

    @Test
    fun `what the phone answered never spoils what the rules had right`() {
        val rules = Trial.rules(today)
        for ((name, lines) in listOf("everyday" to Trial.everyday, "hard" to Trial.hard, "fresh" to Trial.fresh)) {
            val byRules = lines.filter { it.isRight(rules.read(it.text), today) }.toSet()
            val both = lines.filter { line ->
                val nano = wrong[line.text]?.let { BetterInstructions.parse(it, today)!! }
                    ?: line.expected.map { SpokenTransaction(it.amount.toString(), it.direction, it.kind, date = today.minusDays(it.daysAgo).toString().takeIf { _ -> it.daysAgo > 0 }) }
                line.isRight(together(line.text, rules.read(line.text), nano), today)
            }.toSet()
            println("TOGETHER $name: rules ${byRules.size}, together ${both.size} of ${lines.size}; still wrong: ${(lines - both).map { it.text }}")
            assertEquals(emptyList(), (byRules - both).map { it.text })
        }
    }
}
