package io.github.muhatuf.lhgo

import io.github.muhatuf.lhgo.data.WordFilter
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ModerationTest {
    @Test fun refusedWordsAreCaughtInAnyCase() {
        listOf(
            "Quel connard", "SALOPE !", "c'est du porno", "Espèce de pédé.", "sale arabe",
            "Heil Hitler", "fuck this", "nique", "Bougnoule", "va voir mes NUDES",
        ).forEach { assertTrue(WordFilter.flagged(it), it) }
    }

    @Test fun ordinaryPostsPass() {
        listOf(
            "Coucher de soleil sur la plage du Havre", "Bus en retard ce matin", "Randonnée pédestre à Sainte-Adresse",
            "Une vue unique depuis le Volcan", "Rue Victor Hugo", "Le phare de la Hève", "Disputes au marché ?",
            "Computer club au Tetris", "Spicy ramen rue de Paris", "Bonne connaissance du quartier", "",
        ).forEach { assertFalse(WordFilter.flagged(it), it) }
    }
}
