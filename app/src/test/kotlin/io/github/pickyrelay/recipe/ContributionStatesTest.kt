package io.github.pickyrelay.recipe

import io.github.pickyrelay.recipe.ContributionState.Stage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** How far contributed formats got, as a recipe list tells it (contracts/list.md §2-1). */
class ContributionStatesTest {
    private fun list(contributions: String?): RecipeList = checkNotNull(
        RecipeList.parse(
            ("""{"schema":1,"version":3,"published":"2026-12-23","recipes":[]""" + (contributions?.let { ""","contributions":$it""" } ?: "") + "}").toByteArray(),
        ),
    )

    @Test
    fun readsTheStatesByTheNumberOfTheIssue() {
        val states = list(
            """{
              "61":{"state":"added","recipe":"kr.bank.transactions","app":"com.example.bank"},
              "97":{"state":"making"},
              "128":{"state":"known","recipe":"kr.bank.transactions","from":"15882100"},
              "130":{"state":"removed"}
            }""",
        ).contributions
        assertEquals(setOf(61, 97, 128, 130), states.keys)
        assertEquals(Stage.ADDED, states.getValue(61).stage)
        assertEquals("kr.bank.transactions", states.getValue(61).recipe)
        assertEquals("com.example.bank", states.getValue(61).app)
        assertNull(states.getValue(61).from)
        assertEquals(Stage.MAKING, states.getValue(97).stage)
        assertNull(states.getValue(97).recipe)
        assertEquals(Stage.KNOWN, states.getValue(128).stage)
        assertEquals("15882100", states.getValue(128).from)
        assertEquals(Stage.REMOVED, states.getValue(130).stage)
    }

    @Test
    fun aListWithoutThemHasNone() {
        assertTrue(list(null).contributions.isEmpty())
        assertTrue(list("{}").contributions.isEmpty())
        // Not what the contract says: the rest of the list is read all the same.
        assertTrue(list("[]").contributions.isEmpty())
        assertTrue(list("null").contributions.isEmpty())
        assertEquals(3, list("7").version)
    }

    @Test
    fun whatALaterListAddsIsLeftOut() {
        val states = list(
            """{
              "61":{"state":"added","recipe":"kr.bank.transactions","app":"com.example.bank","note":"a field of a later list"},
              "62":{"state":"shipped"},
              "63":"added",
              "064":{"state":"making"},
              "0":{"state":"making"},
              "-5":{"state":"making"},
              "99999999999":{"state":"making"},
              "x":{"state":"making"},
              "65":{"state":7},
              "66":{}
            }""",
        ).contributions
        assertEquals("only the entry this app can read", setOf(61), states.keys)
    }

    @Test
    fun theExampleOfTheContractIsRead() {
        val list = checkNotNull(RecipeList.parse(File(RepoFiles.root, "contracts/list/examples/valid/with-contributions.json").readBytes()))
        assertTrue(list.contributions.isNotEmpty())
        assertTrue(list.contributions.values.any { it.stage == Stage.ADDED && it.recipe != null })
    }
}
