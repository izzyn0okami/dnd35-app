package com.example.dnd35.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Confere as decisões puras por trás das animações das cartas de criaturas:
 * quando o arrasto troca de carta e qual faixa de raridade o ND recebe.
 */
class CreatureCardAnimationTest {

    @Test
    fun dragPastThresholdChangesCard() {
        assertEquals(
            CreatureCardDragDecision.NEXT,
            creatureCardDragDecision(offsetPx = -140f, velocityPxPerSecond = 0f)
        )
        assertEquals(
            CreatureCardDragDecision.PREVIOUS,
            creatureCardDragDecision(offsetPx = 140f, velocityPxPerSecond = 0f)
        )
    }

    @Test
    fun fastFlickChangesCardEvenWithShortDrag() {
        assertEquals(
            CreatureCardDragDecision.NEXT,
            creatureCardDragDecision(offsetPx = -30f, velocityPxPerSecond = -1200f)
        )
        assertEquals(
            CreatureCardDragDecision.PREVIOUS,
            creatureCardDragDecision(offsetPx = 30f, velocityPxPerSecond = 1200f)
        )
    }

    @Test
    fun shortSlowDragReturnsToTheStack() {
        assertEquals(
            CreatureCardDragDecision.RETURN,
            creatureCardDragDecision(offsetPx = -60f, velocityPxPerSecond = -200f)
        )
        assertEquals(
            CreatureCardDragDecision.RETURN,
            creatureCardDragDecision(offsetPx = 0f, velocityPxPerSecond = 0f)
        )
    }

    @Test
    fun rarityTierFollowsChallengeRatingBands() {
        assertEquals(0, creatureCardRarityTier(1.0 / 3.0))
        assertEquals(0, creatureCardRarityTier(1.0))
        assertEquals(1, creatureCardRarityTier(4.0))
        assertEquals(2, creatureCardRarityTier(7.0))
        assertEquals(3, creatureCardRarityTier(13.0 - 1.0))
        assertEquals(4, creatureCardRarityTier(13.0))
        assertEquals(5, creatureCardRarityTier(20.0))
    }
}
