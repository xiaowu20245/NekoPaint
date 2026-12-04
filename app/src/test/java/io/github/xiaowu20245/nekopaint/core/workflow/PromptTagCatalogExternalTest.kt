package io.github.xiaowu20245.nekopaint.core.workflow

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PromptTagCatalogExternalTest {

    @After
    fun resetCatalog() {
        PromptTagCatalog.setOverlaySuggestions(emptyList(), emptyList())
    }

    @Test
    fun `external entries extend search and local translation`() {
        PromptTagCatalog.setExternalSuggestions(
            listOf(
                PromptTagSuggestion(
                    tag = "glowing eyes",
                    zh = "发光眼睛",
                    aliases = listOf("眼睛发光"),
                ),
            ),
        )

        assertEquals(1, PromptTagCatalog.externalCount)
        assertTrue(
            PromptTagCatalog.search("glowing").any { it.tag == "glowing eyes" },
        )
        assertTrue(
            PromptTagCatalog.searchAll("glowing").any { it.tag == "glowing eyes" },
        )
        assertEquals(
            "glowing eyes",
            PromptTagCatalog.translateChinese("眼睛发光"),
        )
    }

    @Test
    fun `built in tag wins over duplicate external tag`() {
        PromptTagCatalog.setExternalSuggestions(
            listOf(
                PromptTagSuggestion(
                    tag = "fox ears",
                    zh = "外部翻译",
                ),
            ),
        )

        assertEquals(1, PromptTagCatalog.externalCount)
        assertEquals(
            "狐狸耳朵",
            PromptTagCatalog.zhFor("fox ears"),
        )
    }

    @Test
    fun `custom entry overrides built in zh and adds searchable aliases`() {
        PromptTagCatalog.setOverlaySuggestions(
            external = emptyList(),
            custom = listOf(
                PromptTagSuggestion(
                    tag = "white thighhighs",
                    zh = "纯白过膝袜",
                    aliases = listOf("长筒白丝"),
                ),
            ),
        )

        assertEquals("纯白过膝袜", PromptTagCatalog.zhFor("white thighhighs"))
        assertEquals("white thighhighs", PromptTagCatalog.translateChinese("长筒白丝"))
        assertEquals("white thighhighs", PromptTagCatalog.translateChinese("白丝"))
        assertTrue(
            PromptTagCatalog.searchAll("长筒白丝").any { it.tag == "white thighhighs" },
        )
    }

    @Test
    fun `custom entry with blank zh preserves base zh and merges aliases`() {
        PromptTagCatalog.setOverlaySuggestions(
            external = listOf(
                PromptTagSuggestion("custom_ext", "外部默认", listOf("原别名")),
            ),
            custom = listOf(
                PromptTagSuggestion("custom_ext", "", listOf("新别名")),
            ),
        )

        assertEquals("外部默认", PromptTagCatalog.zhFor("custom_ext"))
        assertEquals("custom_ext", PromptTagCatalog.translateChinese("原别名"))
        assertEquals("custom_ext", PromptTagCatalog.translateChinese("新别名"))
    }

    @Test
    fun `findBaseSuggestion prefers built in and ignores custom only entries`() {
        PromptTagCatalog.setOverlaySuggestions(
            external = listOf(
                PromptTagSuggestion("fox ears", "外部翻译"),
                PromptTagSuggestion("ext_only", "仅外部"),
            ),
            custom = listOf(
                PromptTagSuggestion("fox ears", "我的狐耳"),
                PromptTagSuggestion("my_only_tag", "仅自定义"),
            ),
        )

        assertEquals("狐狸耳朵", PromptTagCatalog.findBaseSuggestion("fox ears")?.zh)
        assertEquals("仅外部", PromptTagCatalog.findBaseSuggestion("ext_only")?.zh)
        assertNull(PromptTagCatalog.findBaseSuggestion("my_only_tag"))
    }

    @Test
    fun `parseCustomAliases splits delimiters keeps inner spaces and deduplicates`() {
        val parsed = parseCustomAliases(
            raw = "白丝, white socks、长筒白袜;白丝；\n白色过膝袜",
            excludeZh = "白色过膝袜",
        )

        assertEquals(listOf("白丝", "white socks", "长筒白袜"), parsed)
    }
}
