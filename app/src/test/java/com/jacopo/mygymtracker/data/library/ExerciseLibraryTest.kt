package com.jacopo.mygymtracker.data.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Runs against the real bundled asset, so a bad regeneration of `library.json` fails here. */
class ExerciseLibraryTest {

    private val library = File("src/main/assets/exdb/library.json").inputStream().use(ExerciseLibrary::parse)

    @Test
    fun everyNameAndAlias_matchesBackToItsEntry() {
        assertTrue(library.entries.size > 1000)
        assertEquals(library.entries.size, library.entries.map { it.id }.toSet().size)
        for (entry in library.entries) {
            for (name in listOf(entry.name) + entry.aliases) assertEquals(name, entry, library.match(name))
            assertTrue(entry.name, entry.steps.isNotEmpty())
        }
    }

    @Test
    fun match_ignoresCaseAndPunctuation() {
        assertEquals("Pull Up", library.match("pull-up")?.name)
        assertEquals("Bench Press (Barbell)", library.match(" BENCH press ")?.name)
        assertEquals(null, library.match("Pull down corda"))
    }

    @Test
    fun search_needsEveryWord_andRanksExactThenPrefixThenShort() {
        assertEquals("Pull Up", library.search("pullup").first().name)
        assertEquals("Bench Press (Barbell)", library.search("bench press").first().name)
        assertTrue(library.search("dumbbell curl").any { it.name == "Incline Curl (Dumbbell)" })
        assertTrue(library.search("dumbbell curl").none { it.name == "Bench Press (Dumbbell)" })
        assertEquals(emptyList<Any>(), library.search(" - "))
    }
}
