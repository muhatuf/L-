package io.github.muhatuf.lhgo

import io.github.muhatuf.lhgo.data.WordFilter
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

/** The server refuses the same words as the app: firestore.rules carries WordFilter's list. */
class RulesInStepTest {
    @Test fun firestoreRulesUseTheAppsWordList() {
        val rules = File("../firebase/firestore.rules").readText()
        assertTrue("'${WordFilter.rulesRegex()}'" in rules, "firebase/firestore.rules: clean() is out of step with WordFilter.WORDS")
    }
}
