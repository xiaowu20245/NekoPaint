package io.github.xiaowu20245.nekopaint.core.workflow

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PromptLexiconIndexTest {

    @Test
    fun blankQueryReturnsNothingAndLimitIsCappedAtFifty() {
        val suggestions = (1..80).map { index ->
            PromptTagSuggestion("tag$index", "标签$index")
        }
        val index = PromptLexiconIndex(suggestions)

        assertTrue(index.search("").isEmpty())
        assertTrue(index.search("   ").isEmpty())
        assertEquals(50, index.search("tag", limit = 100).size)
    }

    @Test
    fun searchAllReturnsAllMatchesBeyondFiftyAndPrioritizesPrefixMatches() {
        val suggestions = (1..65).map { index ->
            PromptTagSuggestion("fox_item_$index", "狐狸词条$index")
        } + (1..20).map { index ->
            PromptTagSuggestion("extra_fox_$index", "额外狐狸$index")
        }
        val index = PromptLexiconIndex(suggestions)

        assertTrue(index.searchAll("   ").isEmpty())
        val allResults = index.searchAll("fox")
        assertEquals(85, allResults.size)
        assertTrue(allResults.take(65).all { it.tag.startsWith("fox_") })
        assertTrue(allResults.drop(65).all { it.tag.startsWith("extra_fox_") })
        assertEquals(50, index.search("fox", limit = 100).size)
    }

    @Test
    fun prefixMatchesTagChineseAndAliases() {
        val index = PromptLexiconIndex(
            listOf(
                PromptTagSuggestion("silver hair", "银发", listOf("白发", "电影光")),
                PromptTagSuggestion("smile", "微笑"),
                PromptTagSuggestion("school uniform", "校服"),
                PromptTagSuggestion("kemomimi-chan \\(naga u\\)", "兽耳酱"),
            ),
        )

        assertTrue(index.search("silver").first().tag == "silver hair")
        assertTrue(index.search("银").any { it.tag == "silver hair" })
        assertTrue(index.search("白").any { it.tag == "silver hair" })
        assertTrue(index.search("hair").any { it.tag == "silver hair" })
        assertTrue(index.search("发").any { it.tag == "silver hair" })
        assertEquals(
            setOf("silver hair", "smile", "school uniform"),
            index.search("s").map { it.tag }.toSet(),
        )
        assertTrue(index.search("naga").any { it.tag.startsWith("kemomimi-chan") })
        assertTrue(index.search("影").any { it.tag == "silver hair" })
    }

    @Test
    fun bidirectionalRankingPrefersExactThenPrefixThenContains() {
        val index = PromptLexiconIndex(
            listOf(
                PromptTagSuggestion("light white thighhighs", "浅白过膝袜", listOf("长白丝")),
                PromptTagSuggestion("thighhighs", "过膝袜", listOf("白丝袜")),
                PromptTagSuggestion("white thighhighs", "白色过膝袜", listOf("白丝")),
                PromptTagSuggestion("other hair", "浅银发"),
                PromptTagSuggestion("silver hair", "银发", listOf("白银发")),
                PromptTagSuggestion("silver hairband", "银发饰"),
                PromptTagSuggestion("dark silver", "暗银"),
                PromptTagSuggestion("silver", "银色"),
            ),
        )

        val chineseAliasResults = index.searchAll("白丝")
        assertEquals(
            listOf("white thighhighs", "thighhighs", "light white thighhighs"),
            chineseAliasResults.map { it.tag },
        )

        val chineseExactAndPrefix = index.searchAll("银发")
        assertEquals(
            listOf("silver hair", "silver hairband", "other hair"),
            chineseExactAndPrefix.map { it.tag },
        )

        val englishResults = index.searchAll("silver")
        assertEquals(
            listOf("silver", "silver hair", "silver hairband", "dark silver"),
            englishResults.map { it.tag },
        )
    }
}
