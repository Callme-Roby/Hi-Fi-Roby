package app.socle

import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.performScrollTo
import app.socle.data.Source
import app.socle.spotify.Account
import app.socle.spotify.Can
import app.socle.spotify.Item
import app.socle.spotify.Link
import app.socle.spotify.Now
import app.socle.spotify.Shelf
import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import app.socle.audio.Output
import app.socle.audio.EqLink
import app.socle.audio.SpotifyProbe
import app.socle.data.Covers
import app.socle.data.Presets
import app.socle.data.Settings
import app.socle.data.Track
import app.socle.ui.SocleApp
import app.socle.ui.colorsFor
import app.socle.visual.Palette
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Dessine chaque écran, couché et debout, dans app/build/captures. Sert à comparer avec la maquette. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class)
class ScreensTest {
    @get:Rule val rule = createComposeRule()

    private val names = listOf(
        "Dernier bain" to "Les Heures Claires", "Citron pressé" to "Mona Vasco", "Minuit vingt" to "Atelier Nocturne",
        "Grand plongeon" to "Bassin Olympique", "Face B" to "Diamant Neuf",
    )
    private val demo = names.mapIndexed { i, (t, a) ->
        Track("test:$i", t, a, listOf(204L, 176, 231, 192, 218)[i] * 1000, "R&B", "Album", 1)
    }

    private fun state(change: SocleState.() -> Unit = {}) = SocleState().apply {
        settings = Settings(playlistId = "tout", playlistName = "Tous tes titres")
        library = demo; queue = demo; allowed = true
        durationMs = 204_000; positionMs = 72_000; volume = 60
        output = Output("LN01A", true); mayBlockNotifications = true
        change()
    }

    private fun shoot(name: String, s: SocleState) {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val covers = Covers(app)
        listOf(0xFFE8452F, 0xFFFF8F1C, 0xFF4A1541, 0xFF17A3A8, 0xFFF4708D).forEachIndexed { i, c ->
            if (i != 4) covers.put("test:$i", Bitmap.createBitmap(200, 200, Bitmap.Config.ARGB_8888).also {
                Canvas(it).apply { drawColor(c.toInt()); drawCircle(100f, 100f, 60f, Paint().apply { color = Color.WHITE }) }
            })
        }
        rule.setContent { SocleApp(s, object : SocleActions {}, covers, SpotifyProbe(app).also { it.link = link }) }
        rule.onRoot().captureRoboImage("build/captures/$name.png")
    }

    private var link = EqLink.OFF

    private fun wide() = RuntimeEnvironment.setQualifiers("fr-w891dp-h411dp-land-xhdpi")
    private fun tall() = RuntimeEnvironment.setQualifiers("fr-w411dp-h891dp-port-xhdpi")

    private fun both(name: String, wide: Boolean, change: SocleState.() -> Unit) {
        if (wide) wide() else tall()
        shoot((if (wide) "land-" else "port-") + name, state(change))
    }

    @Test fun lectureCouche() = both("play", true) {}
    @Test fun lectureDebout() = both("play", false) {}
    @Test fun sonCouche() = both("son", true) { screen = Screen.SOUND }
    @Test fun sonDebout() = both("son", false) { screen = Screen.SOUND }
    @Test fun fileCouche() = both("file", true) { screen = Screen.QUEUE }
    @Test fun fileDebout() = both("file", false) { screen = Screen.QUEUE }
    @Test fun soireeCouche() = both("fete", true) { screen = Screen.PARTY }
    @Test fun soireeDebout() = both("fete", false) { screen = Screen.PARTY }
    @Test fun reglagesCouche() = both("reg", true) { screen = Screen.SETTINGS }
    @Test fun reglagesDebout() = both("reg", false) { screen = Screen.SETTINGS }
    @Test fun spotifyCouche() = both("spotify", true) { screen = Screen.SPOTIFY }
    @Test fun spotifyDebout() = both("spotify", false) { screen = Screen.SPOTIFY }
    @Test fun codeCouche() = both("pin", true) { pinMode = PinMode.NEW; pinMessage = "Quatre chiffres, demandés pour finir la soirée." }
    @Test fun codeDebout() = both("pin", false) { pinMode = PinMode.NEW; pinMessage = "Quatre chiffres, demandés pour finir la soirée." }

    @Test fun dixBandes() = both("son10", false) {
        screen = Screen.SOUND
        settings = settings.copy(fine = true, genresTab = true, eq = Presets.genres[2].gains, preset = "Électro", bassOn = true)
    }
    @Test fun sansAcces() = both("vide", true) { queue = emptyList(); library = emptyList(); allowed = false; output = Output("Téléphone", false) }
    @Test fun disqueParDefaut() = both("disque", true) { index = 4; locked = true; settings = settings.copy(theme = "Deezer", color = "#a238ff") }
    @Test fun soireeGardee() = both("fete-garde", false) { screen = Screen.PARTY; guarded = true }

    // ---- Spotify : une interface par type de compte

    private fun item(i: Int, title: String, sub: String, folder: Boolean = true) =
        Item("$i", "spotify:playlist:$i", title, sub, "test:${i % 4}", true, folder)

    private fun SocleState.spotify(kind: Account, can: Can) {
        settings = settings.copy(source = Source.SPOTIFY)
        durationMs = 204_000; positionMs = 72_000; playing = true
        spotify.apply {
            installed = true; access = true; account = kind
            link = if (kind == Account.UNKNOWN) Link.OFF else Link.ON
            now = Now(demo[0].copy(id = "spotify:track:0", cover = "test:0"), true, 72_000, can)
            if (link == Link.ON) shelves = listOf(
                Shelf("Écouté récemment", listOf(item(0, "Soirée d'été", "Playlist"), item(1, "Électro douce", "Playlist"), item(2, "Minuit", "Album"))),
                Shelf("Fait pour toi", listOf(item(3, "Découvertes", "Playlist"), item(4, "Radar", "Playlist"))),
            )
        }
    }
    private val freeCan = Can(next = true)

    @Test fun gratuitLecture() {
        both("sp-gratuit-play", false) { spotify(Account.FREE, freeCan) }
        rule.onNodeWithText("Spotify gratuit").assertExists()
        rule.onNodeWithContentDescription("Lecture aléatoire").assertDoesNotExist()
        rule.onNodeWithContentDescription("Morceau suivant").assertIsEnabled()
        rule.onNodeWithContentDescription("Morceau précédent").assertIsNotEnabled()
        rule.onNodeWithContentDescription("Position dans le morceau").assertIsNotEnabled()
        // La pastille n'est pas posée sur la pochette de Spotify.
        rule.onNodeWithContentDescription("Lecture depuis").assertDoesNotExist()
    }
    @Test fun premiumLecture() {
        both("sp-premium-play", false) { spotify(Account.PREMIUM, Can.ALL) }
        rule.onNodeWithText("Spotify Premium").assertExists()
        for (d in listOf("Lecture aléatoire", "Répéter ce morceau", "Morceau précédent", "Position dans le morceau"))
            rule.onNodeWithContentDescription(d).assertIsEnabled()
    }
    /** L'abonnement change pendant que l'appli est ouverte : l'interface suit, dans les deux sens. */
    @Test fun changementDeCompte() {
        tall()
        val s = state { spotify(Account.FREE, freeCan) }
        shoot("sp-gratuit-play", s)
        s.spotify.account = Account.PREMIUM; rule.waitForIdle()
        rule.onNodeWithContentDescription("Lecture aléatoire").assertExists()
        s.spotify.account = Account.FREE; rule.waitForIdle()
        rule.onNodeWithContentDescription("Lecture aléatoire").assertDoesNotExist()
    }
    @Test fun gratuitLectureCouche() = both("sp-gratuit-play", true) { spotify(Account.FREE, freeCan) }
    @Test fun premiumLectureCouche() = both("sp-premium-play", true) { spotify(Account.PREMIUM, Can.ALL) }
    @Test fun petitPremium() {
        RuntimeEnvironment.setQualifiers("fr-w640dp-h360dp-land-xhdpi")
        shoot("sp-petit", state { spotify(Account.PREMIUM, Can.ALL) })
    }
    @Test fun gratuitFile() = both("sp-gratuit-file", false) { screen = Screen.QUEUE; spotify(Account.FREE, freeCan) }
    @Test fun premiumFile() = both("sp-premium-file", false) { screen = Screen.QUEUE; spotify(Account.PREMIUM, Can.ALL) }
    @Test fun premiumTitres() = both("sp-premium-titres", false) {
        screen = Screen.QUEUE; spotify(Account.PREMIUM, Can.ALL)
        spotify.opened = item(0, "Soirée d'été", "Playlist")
        spotify.tracks = demo.mapIndexed { i, t -> item(i, t.title, t.artist, false).copy(uri = "spotify:track:$i") }
    }
    @Test fun inconnuFile() = both("sp-inconnu-file", false) { screen = Screen.QUEUE; spotify(Account.UNKNOWN, freeCan) }
    @Test fun inconnuFileCouche() = both("sp-inconnu-file", true) { screen = Screen.QUEUE; spotify(Account.UNKNOWN, freeCan) }
    /** Pendant la soirée, rien ne doit ouvrir Spotify. */
    @Test fun inconnuFileVerrouillee() {
        both("sp-inconnu-verrou", false) { screen = Screen.QUEUE; locked = true; spotify(Account.UNKNOWN, freeCan) }
        rule.onNodeWithText("Ouvrir Spotify").assertDoesNotExist()
        rule.onNodeWithContentDescription("Chercher dans Spotify").assertDoesNotExist()
        rule.onNodeWithText("Vérifier mon compte").assertDoesNotExist()
    }
    @Test fun sansAccesSpotify() = both("sp-sans-acces", true) {
        spotify(Account.UNKNOWN, freeCan); spotify.access = false; spotify.now = null; playing = false
    }
    @Test fun lien() = both("sp-lien", false) { screen = Screen.LINK; spotify(Account.UNKNOWN, freeCan); spotify.access = false }
    @Test fun lienEntendu() = both("sp-lien-entendu", false) { screen = Screen.LINK; spotify(Account.UNKNOWN, freeCan); spotify.access = false; spotify.heard = true }
    @Test fun lienCouche() = both("sp-lien", true) { screen = Screen.LINK; spotify(Account.FREE, freeCan) }
    @Test fun sonSpotify() { link = EqLink.ACTIVE; both("sp-son", true) { screen = Screen.SOUND; spotify(Account.UNKNOWN, freeCan) } }
    @Test fun sonSpotifyDebout() { link = EqLink.ACTIVE; both("sp-son", false) { screen = Screen.SOUND; spotify(Account.UNKNOWN, freeCan) } }
    @Test fun sonSpotifyAttente() { link = EqLink.WAITING; both("sp-son-attente", false) { screen = Screen.SOUND; spotify(Account.UNKNOWN, freeCan) } }
    @Test fun reglagesSpotify() {
        both("sp-reg", false) { screen = Screen.SETTINGS; spotify(Account.FREE, freeCan) }
        rule.onNodeWithText("Connexion à Spotify").performScrollTo()
        rule.onRoot().captureRoboImage("build/captures/port-sp-reg.png")
    }

    /** En paysage, la marge à gauche de la pochette est égale à celle à droite du lecteur. */
    private fun balanced(name: String, w: Int, h: Int) {
        RuntimeEnvironment.setQualifiers("fr-w${w}dp-h${h}dp-land-xhdpi")
        shoot(name, state { positionMs = 0 })
        val cover = rule.onNodeWithTag("pochette").getUnclippedBoundsInRoot()
        val bar = rule.onNodeWithContentDescription("Position dans le morceau").getUnclippedBoundsInRoot()
        assertEquals("marges", cover.left.value, w - bar.right.value, 1f)
        assertTrue("trop serré : ${cover.left}", cover.left.value >= 15.5f)
        assertTrue("écart ${bar.left - cover.right}", (bar.left - cover.right).value in 40f..70f)
    }
    @Test fun margesRedmi() = balanced("marges-redmi", 986, 443)
    @Test fun margesMoyen() = balanced("marges-moyen", 891, 411)
    @Test fun margesPetit() = balanced("marges-petit", 640, 360)
    @Test fun margesTablette() = balanced("marges-tablette", 1280, 800)

    /** Les marges de la caméra rétrécissent l'écran : le mini-lecteur garde sa pochette et son titre. */
    @Test fun miniLecteurEtroit() {
        RuntimeEnvironment.setQualifiers("fr-w816dp-h391dp-land-xhdpi")
        shoot("mini-etroit", state { screen = Screen.SOUND })
        assertEquals(1, rule.onAllNodesWithText("Dernier bain").fetchSemanticsNodes().size)
    }

    @Test fun petitEcran() {
        RuntimeEnvironment.setQualifiers("fr-w640dp-h360dp-land-xhdpi")
        shoot("petit-play", state())
    }
    @Test fun petitEcranSon() {
        RuntimeEnvironment.setQualifiers("fr-w360dp-h640dp-port-xhdpi")
        shoot("petit-son", state { screen = Screen.SOUND })
    }

    private val long = Track(
        "test:0", "Une chanson au titre vraiment interminable qui ne tiendra jamais sur une seule ligne",
        "Le Grand Orchestre Philharmonique des Nuits Blanches et des Petits Matins", 200_000,
    )

    /** Barre du portrait : mesures demandées par Roby, titre très long, progression au quart. */
    private fun bar(name: String, w: Int, h: Int, theme: String = "", color: String = "#f0a43c") {
        RuntimeEnvironment.setQualifiers("fr-w${w}dp-h${h}dp-port-xhdpi")
        shoot(name, state {
            screen = Screen.QUEUE; queue = listOf(long) + demo.drop(1)
            durationMs = 200_000; positionMs = 50_000; settings = settings.copy(theme = theme, color = color)
        })
        val b = rule.onNodeWithTag("mini-lecteur").getUnclippedBoundsInRoot()
        val nav = rule.onNodeWithTag("navigation").getUnclippedBoundsInRoot()
        assertEquals(8f, b.left.value, .5f)
        assertEquals(w - 8f, b.right.value, .5f)
        assertEquals("espace avec la navigation", 8f, (nav.top - b.bottom).value, .5f)
        assertEquals("hauteur : bouton de 48 et marges de 8", 64f, (b.bottom - b.top).value, .5f)

        // La ligne : un quart de la barre, dans la couleur d'accent, sur les 3 derniers dp.
        val image = BitmapFactory.decodeFile("build/captures/$name.png")
        val accent = colorsFor(Settings(color = color)).accent.toArgb()
        val y = ((b.bottom.value - 1.5f) * 2).toInt()
        val ends = (0 until image.width).filter { image.getPixel(it, y) == accent }
        assertEquals("fin de la ligne", 8 + (w - 16) * .25f, ends.last() / 2f, 1.5f)
        assertTrue("rien au-dessus des 3 dp", (0 until image.width).none { image.getPixel(it, ((b.bottom.value - 4.5f) * 2).toInt()) == accent })
        // Le coin arrondi n'est pas dépassé.
        assertTrue(image.getPixel(17, (b.bottom.value * 2).toInt() - 1) != accent)
    }

    @Test fun barrePetitEcran() = bar("barre-petit", 320, 568)
    @Test fun barreMoyenEcran() = bar("barre-moyen", 360, 640, "Deezer", "#a238ff")
    @Test fun barreGrandEcran() = bar("barre-grand", 480, 1040)

    @Test fun barreAbsenteEnLecture() {
        tall(); shoot("port-play", state())
        rule.onNodeWithTag("mini-lecteur").assertDoesNotExist()
    }

    /** Afficher ou masquer la barre ne déplace pas la navigation, et le bas de la liste reste atteignable. */
    @Test fun barreNeDecaleRien() {
        tall()
        val s = state()
        shoot("port-play", s)
        val before = rule.onNodeWithTag("navigation").getUnclippedBoundsInRoot()
        s.screen = Screen.QUEUE
        rule.waitForIdle()
        assertEquals(before, rule.onNodeWithTag("navigation").getUnclippedBoundsInRoot())
        rule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Ces playlists sont faites", substring = true))
        val last = rule.onNodeWithText("Ces playlists sont faites", substring = true).getUnclippedBoundsInRoot()
        val bar = rule.onNodeWithTag("mini-lecteur").getUnclippedBoundsInRoot()
        assertTrue("${last.bottom} sous ${bar.top}", last.bottom <= bar.top)
        rule.onRoot().captureRoboImage("build/captures/barre-bas-de-liste.png")
    }

    /** La ligne suit la position, revient à zéro au changement de morceau, et va jusqu'au bout. */
    @Test fun barreSuitLaPosition() {
        tall()
        val s = state { screen = Screen.PARTY; positionMs = 0 }
        shoot("barre-suivi", s)
        val b = rule.onNodeWithTag("mini-lecteur").getUnclippedBoundsInRoot()
        val accent = colorsFor(Settings()).accent.toArgb()
        fun line(): Float {
            rule.waitForIdle()
            rule.onRoot().captureRoboImage("build/captures/barre-suivi.png")
            val i = BitmapFactory.decodeFile("build/captures/barre-suivi.png")
            val y = ((b.bottom.value - 1.5f) * 2).toInt()
            return ((0 until i.width).lastOrNull { i.getPixel(it, y) == accent } ?: 16) / 2f - 8
        }
        val full = 411 - 16f
        assertEquals(0f, line(), 1f)
        s.positionMs = 102_000; assertEquals(full / 2, line(), 1.5f)
        s.index = 1; s.durationMs = 176_000; s.positionMs = 0; assertEquals(0f, line(), 1f)
        // Au bout, à cette hauteur, l'arrondi de 10 dp cache les 5 derniers dp : la ligne le suit sans dépasser.
        s.positionMs = 176_000; assertEquals(full - 5.2f, line(), 1.5f)
    }

    @Test fun `quatre couleurs tirees de la pochette`() {
        val px = IntArray(48 * 48) { if (it % 48 < 24) 0xFFE02020.toInt() else 0xFF2040E0.toInt() }
        val p = Palette.from(px)
        assertEquals(12, p.size)
        assertTrue(p.all { it in 0f..1f })
        assertTrue("rouge puis bleu, ou l'inverse", (p[0] > .8f && p[5] > .8f) || (p[2] > .8f && p[3] > .8f))
        // Une image toute noire ne doit pas faire planter le calcul.
        assertTrue(Palette.from(IntArray(48 * 48) { 0xFF000000.toInt() }).all { it.isFinite() })
    }
}
