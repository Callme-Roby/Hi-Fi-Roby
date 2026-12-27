package app.socle

import app.socle.data.GenreMapper
import app.socle.data.Playlists
import app.socle.data.Presets
import app.socle.data.SavedParty
import app.socle.data.Track
import app.socle.data.clock
import app.socle.party.PartyLock
import app.socle.ui.decibels
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DataTest {
    @Test fun `les genres des fichiers sont ramenes aux dix genres`() {
        val cases = mapOf(
            "Hip-Hop/Rap" to "Rap", "Deep House" to "Électro", "Hard Rock" to "Rock", "Classic Rock" to "Rock",
            "Heavy Metal" to "Métal", "Classical" to "Classique", "R&B/Soul" to "R&B", "Indie Pop" to "Pop",
            "Variété française" to "Pop", "Dub" to "Reggae", "Dubstep" to "Électro", "Folk" to "Acoustique",
            "Bossa Nova" to "Jazz", "Électronique" to "Électro",
        )
        for ((raw, expected) in cases) assertEquals(raw, expected, GenreMapper.map(raw))
        for (raw in listOf(null, "", "Podcast", "Autre")) assertNull(GenreMapper.map(raw))
        for (g in Presets.genres) assertEquals(g.name, GenreMapper.map(g.name))
    }

    @Test fun `chaque preset a dix bandes`() {
        assertTrue((Presets.profiles + Presets.genres).all { it.gains.size == 10 })
    }

    private val tracks = listOf(
        Track("1", "Première neige", "Les Heures Claires", 243_000, "Jazz", "Hiver", 7),
        Track("2", "Néon mouillé", "Rue Basse", 207_000, "Électro", "Hiver", 7),
        Track("3", "Mangue", "Mona Vasco", 214_000, "Reggae"),
    )

    @Test fun `la recherche ignore accents, majuscules et ordre des mots`() {
        assertEquals(listOf("1"), Playlists.search(tracks, "PREMIERE").map { it.id })
        assertEquals(listOf("2"), Playlists.search(tracks, "basse neon").map { it.id })
        assertEquals(listOf("2"), Playlists.search(tracks, "electro").map { it.id })
        assertTrue(Playlists.search(tracks, "  ").isEmpty())
        assertTrue(Playlists.search(tracks, "inexistant").isEmpty())
    }

    @Test fun `les playlists viennent des fichiers`() {
        val l = Playlists.from(tracks, emptyList())
        assertEquals(listOf("Tous tes titres", "Hiver"), l.map { it.name })
        assertTrue(Playlists.from(emptyList(), emptyList()).isEmpty())
    }

    @Test fun `durees et decibels s'ecrivent comme dans la maquette`() {
        assertEquals("1:12", clock(72_000))
        assertEquals("0:00", clock(-5))
        assertEquals(listOf("−6", "+1,5", "0", "−0,5"), listOf(-6f, 1.4f, 0.1f, -.5f).map(::decibels))
    }

    @Test fun `le code ouvre, et cinq erreurs font attendre 30 secondes`() {
        var now = 1_000_000L
        var saved = SavedParty()
        val lock = PartyLock(saved, { now }) { saved = it }
        assertFalse(lock.hasCode)
        lock.setCode("1234")
        lock.lock()
        assertFalse("le code ne doit pas être écrit en clair", "1234" in saved.toString())
        repeat(4) { assertEquals(PartyLock.Result.WRONG, lock.tryUnlock("0000")) }
        assertEquals(PartyLock.Result.WAIT, lock.tryUnlock("0000"))
        assertEquals(30, lock.waitSeconds())
        assertEquals("même le bon code attend", PartyLock.Result.WAIT, lock.tryUnlock("1234"))

        // Fermer l'appli de force ne remet pas le compteur à zéro.
        val again = PartyLock(saved, { now }) { saved = it }
        assertTrue(again.locked)
        assertEquals(PartyLock.Result.WAIT, again.tryUnlock("1234"))
        now += 30_000
        assertEquals(PartyLock.Result.OPEN, again.tryUnlock("1234"))
        assertFalse(saved.locked)
    }

    @Test fun `si l'horloge recule, l'attente reste de 30 secondes au plus`() {
        var now = 10_000_000L
        val lock = PartyLock(SavedParty(), { now }) {}
        lock.setCode("1234"); lock.lock()
        repeat(5) { lock.tryUnlock("0000") }
        now -= 5_000_000
        assertEquals(30, lock.waitSeconds())
        now += 30_000
        assertEquals(PartyLock.Result.OPEN, lock.tryUnlock("1234"))
    }
}
