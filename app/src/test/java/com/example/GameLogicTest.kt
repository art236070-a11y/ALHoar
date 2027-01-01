package com.example

import com.example.game.BottleGenerator
import com.example.game.BottleShape
import com.example.game.GameViewModel
import com.example.game.OutcomeKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GameLogicTest {

    @Test
    fun evaluateOutcome_hitsPerfectAtCenter() {
        val bottle = BottleGenerator.initialBottle()
        val outcome = GameViewModel.evaluateOutcome(
            waterLevel = bottle.targetCenter,
            bottle = bottle,
            isForcedOverflow = false,
        )
        assertEquals(OutcomeKind.PERFECT, outcome)
    }

    @Test
    fun evaluateOutcome_hitsGoodInsideBandEdge() {
        val bottle = BottleGenerator.initialBottle()
        val outcome = GameViewModel.evaluateOutcome(
            waterLevel = bottle.targetBottom + 0.005f,
            bottle = bottle,
            isForcedOverflow = false,
        )
        assertEquals(OutcomeKind.GOOD, outcome)
    }

    @Test
    fun evaluateOutcome_detectsTooLowTooHighAndOverflow() {
        val bottle = BottleGenerator.initialBottle()
        assertEquals(
            OutcomeKind.TOO_LOW,
            GameViewModel.evaluateOutcome(bottle.targetBottom - 0.01f, bottle, false),
        )
        assertEquals(
            OutcomeKind.TOO_HIGH,
            GameViewModel.evaluateOutcome(bottle.targetTop + 0.01f, bottle, false),
        )
        assertEquals(
            OutcomeKind.OVERFLOW,
            GameViewModel.evaluateOutcome(1.0f, bottle, true),
        )
    }

    @Test
    fun difficultyProgression_narrowsTargetAndIncreasesFlow() {
        val early = BottleGenerator.nextBottle(id = 1, bottlesFilled = 0) { 0.5f }
        val late = BottleGenerator.nextBottle(id = 25, bottlesFilled = 22) { 0.5f }
        assertTrue(late.targetHeight < early.targetHeight)
        assertTrue(late.widthScale < early.widthScale)
        assertTrue(late.flowRate > early.flowRate)
    }

    @Test
    fun flaskCrossSection_narrowsNearTop() {
        val bottomArea = BottleShape.FLASK.crossSectionArea(0.20f, 1.0f)
        val neckArea = BottleShape.FLASK.crossSectionArea(0.80f, 1.0f)
        assertTrue("Flask neck should be narrower than base so water accelerates", neckArea < bottomArea)
    }
}
