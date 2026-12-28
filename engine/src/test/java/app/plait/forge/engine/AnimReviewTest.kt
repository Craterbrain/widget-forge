package app.plait.forge.engine

import app.plait.forge.engine.data.DataSources
import app.plait.forge.engine.render.AnimationInfo
import app.plait.forge.engine.render.FrameCache
import app.plait.forge.engine.render.Motion
import app.plait.forge.engine.render.RenderInput
import app.plait.forge.engine.render.WidgetUpdater
import app.plait.forge.engine.spec.*
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.util.Calendar

/** Findings from reviewing the animation work, each kept as a test so it cannot come back. */
class AnimReviewTest {
    private fun shipped(id: String) = TemplateJson.parse(id, File("../content/src/main/assets/templates/$id.json").readText()).template!!
    private fun line(a: String) = Layer.Shape(ShapeKind.RECT, .5f, .5f, .3f, .1f, 0f, Fill.Solid("@a"), anim = Anim.parse(JSONObject(a)))

    // ---- a picture that steps through photos is drawn by the phase, not by its layer, so equal layers must not be merged ----
    @Test fun aPictureThatStepsThroughPhotosKeepsEveryFrame() {
        for (id in listOf("gif_arch", "gif_heart", "gif_wide", "gif_square")) {
            val t = shipped(id)
            assertTrue(id, t.animated)
            val n = t.animFrames
            val g = Motion.frameGroups(t.withoutOverlay(), n)
            assertEquals("$id: every frame shows another photo, so each is its own picture", n, g.count)
        }
        // and the grouping still merges real pauses
        assertTrue(Motion.frameGroups(shipped("shine_clock").withoutOverlay(), 40).count < 40)
    }

    // ---- the loop check follows every copy through the loop, not only the seam ----
    @Test fun aTrackThatWrapsInTheMiddleOfTheLoopWhileShowingIsCaught() {
        val msg = Anim.problem(line("""{"tracks":[{"p":"dx","from":0,"to":0.3,"cycles":2}]}"""))
        assertNotNull(msg); assertTrue(msg!!, msg.contains("50% of the way through"))
        // the same movement as a bounce, or only once per loop, is continuous
        assertNull(Anim.problem(line("""{"tracks":[{"p":"dx","from":0,"to":0.3,"cycles":2,"mode":"bounce"}]}""")))
        // loop mode wrapping while the layer cannot be seen is fine
        assertNull(Anim.problem(line("""{"tracks":[{"p":"dx","from":0,"to":0.3,"cycles":2},{"p":"alpha","from":0,"to":0,"cycles":2}]}""")))
    }

    @Test fun staggeredCopiesMayHandOverToEachOtherButNotPopIn() {
        // eight identical copies each a share behind: copy 1 at the end looks like copy 2 at the start, which is fine
        assertNull(Anim.problem(line("""{"repeat":8,"tracks":[{"p":"dy","from":0,"to":0.56,"ease":"in"},{"p":"alpha","from":0,"to":1}]}""")))
        // born showing: pops in where the loop starts over
        val pop = Anim.problem(line("""{"repeat":8,"tracks":[{"p":"dy","from":0,"to":0.56,"ease":"in"}]}"""))
        assertTrue(pop, pop!!.contains("pop"))
        // a pause does not hide it (the seam is where the playing part ends)
        assertNotNull(Anim.problem(line("""{"pause":0.5,"tracks":[{"p":"dx","from":0,"to":0.3}]}""")))
    }

    @Test fun somethingTooSmallToSeeIsNotAPop() {
        // a ripple that starts at 0.6% of its size and full opacity is born from nothing
        assertNull(Anim.problem(Layer.Shape(ShapeKind.ELLIPSE, .5f, .5f, .3f, .3f, 0f, Fill.Solid("#00000000"), anim = Anim.parse(JSONObject("""{"repeat":3,"jitter":{"x":0.3,"y":0.2,"seed":7},"tracks":[{"p":"scale","from":0,"to":1.5,"ease":"out"},{"p":"alpha","from":1,"to":0}]}""")))))
    }

    // ---- what to send the launcher: the decision is a plain function ----
    private fun last(frames: String = "f", overlay: String = "o", at: Long = 1_000) = WidgetUpdater.Last(frames, overlay, at)

    @Test fun nothingSentBeforeMeansSendEverything() = assertEquals(WidgetUpdater.Sent.FULL, WidgetUpdater.decide(null, "f", "o", 2_000, true))

    @Test fun nothingChangedMeansSendNothing() = assertEquals(WidgetUpdater.Sent.SKIPPED, WidgetUpdater.decide(last(), "f", "o", 2_000, true))

    @Test fun aNewMinuteSendsOnlyTheClock() = assertEquals(WidgetUpdater.Sent.CLOCK_ONLY, WidgetUpdater.decide(last(), "f", "o2", 2_000, true))

    @Test fun changedFramesSendEverything() = assertEquals(WidgetUpdater.Sent.FULL, WidgetUpdater.decide(last(), "f2", "o", 2_000, true))

    @Test fun anOldCopyIsSentAgainInCaseTheLauncherLostIt() {
        assertEquals(WidgetUpdater.Sent.SKIPPED, WidgetUpdater.decide(last(at = 0), "f", "o", WidgetUpdater.MAX_AGE_MS - 1, true))
        assertEquals(WidgetUpdater.Sent.FULL, WidgetUpdater.decide(last(at = 0), "f", "o", WidgetUpdater.MAX_AGE_MS, true))
    }

    @Test fun somethingOverTheFramesThatCannotBeSentAloneIsNotLeftStale() {
        // the overlay fingerprint changed but there is no separate picture to send: send the whole widget, never skip it
        assertEquals(WidgetUpdater.Sent.FULL, WidgetUpdater.decide(last(), "f", "o2", 2_000, false))
    }

    // ---- a slideshow inside an animated design advances ----
    @Test fun aSlideshowChangesTheFingerprintWhenItIsTimeForTheNextPhoto() {
        val t = Template("t", "t", "x", WidgetSize.SMALL, Fill.Solid("#000000"), 0f,
            listOf(Layer.Image("photos", .5f, .5f, 1f, 1f, cycleMin = 60), Layer.Text("hi", .5f, .5f, .1f, "#ffffff", anim = Anim.parse(JSONObject("""{"tracks":[{"p":"alpha","from":0.2,"to":1,"mode":"bounce"}]}""")))), animFrames = 8)
        fun sig(h: Int, m: Int) = FrameCache.signatureFor(t, RenderInput(emptyMap(), mapOf("photos" to "/x/a.jpg"), Calendar.getInstance().apply { set(2026, 11, 28, h, m, 0) }), listOf(100f to 100f))
        assertEquals(sig(10, 5), sig(10, 50)); assertNotEquals(sig(10, 50), sig(11, 5))
    }

    // ---- the summary a gallery or a checker shows ----
    @Test fun theSummaryOfShineMatchesWhatThePromptPromises() {
        val info = AnimationInfo.of(shipped("shine_clock"))!!
        assertEquals(40, info.frames); assertEquals(16, info.pictures); assertTrue(info.crossFades); assertFalse(info.smooth); assertTrue(info.clockOnTop)
        assertEquals(4.4f, info.loopSeconds, 1e-3f); assertEquals(2.64f, info.restSeconds, 1e-3f); assertTrue(info.problems.isEmpty())
        // the prompt's own worked numbers (frames 40, pause 0.6) are these
        val prompt = AiFeatures.byId("anim")!!.prompt
        assertTrue(prompt.contains("about 16 moving pictures and a rest of 2.6 seconds"))
        assertNull(AnimationInfo.of(shipped("steps_ring")))
    }

    @Test fun theSummaryReportsAnAnimationThatWouldJumpAndOneWithTooManyPictures() {
        val jumpy = shipped("shine_clock").let { t -> t.copy(layers = t.layers.map { if (it.anim != null) (it as Layer.Shape).copy(anim = Anim.parse(JSONObject("""{"tracks":[{"p":"dx","from":0,"to":0.3}]}"""))) else it }) }
        assertTrue(AnimationInfo.of(jumpy)!!.problems.any { it.contains("does not close") })
        // 50 frames that all move: 50 pictures, 24 fit, so it plays 24 frames
        val busy = jumpy.copy(animFrames = 50, layers = jumpy.layers.map { if (it.anim != null) (it as Layer.Shape).copy(anim = Anim.parse(JSONObject("""{"tracks":[{"p":"dx","from":-0.75,"to":0.75}]}"""))) else it })
        val info = AnimationInfo.of(busy)!!
        assertEquals(AnimLimits.MAX_PICTURES, info.frames); assertTrue(info.problems.any { it.contains("different pictures") })
    }

    @Test fun limitsAndTimingsAreOneThing() {
        assertEquals(AnimLimits.FAST_INTERVAL_MS, 110); assertEquals(2.64f, AnimLimits.loopSeconds(24), 1e-3f); assertEquals(5.4f, AnimLimits.loopSeconds(12), 1e-3f)
        assertEquals(AnimLimits.SLOW_INTERVAL_MS, AnimLimits.intervalMs(12)); assertEquals(AnimLimits.FAST_INTERVAL_MS, AnimLimits.intervalMs(13))
    }

    // ---- a record that spins while music plays has to ask the music source, though no layer shows a music value ----
    @Test fun aDesignThatMovesOnlyWhileSomethingIsTrueUsesThatValue() {
        val t = shipped("after_hours")
        assertEquals("music_playing", t.animateWhen)
        assertTrue("music_playing" in DataSources.variablesUsed(t))
        assertTrue(DataSources.needed(t).any { it.id == "music" })
    }
}
