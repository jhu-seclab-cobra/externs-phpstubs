package edu.jhu.cobra.externs.phpstubs

import edu.jhu.cobra.commons.phpmodels.OutputContext
import edu.jhu.cobra.commons.phpmodels.TokenizerLanguage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/**
 * Tests for the tokenizer language the canonical vocabulary declares for cross-site scripting, which names the output
 * context of a value.
 *
 * - `the language declares no target state` — a value at any place of the document can attack it
 * - `a state names the output context of a value written there` — element content, each attribute value delimiter, and
 *   the places that name none
 * - `a script start tag opens a script block that its end tag closes` — start tags with attributes, the `<` inside the
 *   block, and the end tags that return to element content
 * - `a tag that opens no script block keeps its context` — other tag names, an unfinished start tag and a comment
 * - `a script start tag after a comment opener takes the end tag that follows it` — in a string literal, up to the
 *   comment end, and the end tags that close the block without the comment opener or the start tag
 * - `the text of a raw text element holds no tag but its own end tag` — each element, other end tags, longer names and
 *   the text after the element
 * - `an element in svg content is an ordinary one whatever its name` — each element whose text in HTML opens no tag
 * - `the end tag of an svg element without such elements returns to HTML` — raw text and a script block after it
 * - `after an element that can hold HTML in svg content every element is an ordinary one` — title, desc, foreignObject,
 *   a nested svg element, a CDATA section and the content of a math element, up to the end of the text
 * - `an end tag ends after its quoted attribute values` — both quotes, an empty and an unquoted value
 * - `a quoted string literal reads as the attribute value in the same quotes` — both quotes, escapes and line ends
 * - `the end of a string literal returns to script code` — the closing quote and a line end without a backslash
 * - `a template literal and a comment are script code whose quotes open no string` — the three forms and their ends
 * - `a script end tag closes the block from every state` — code, strings, template literals, comments, after a slash
 * - `the rest of a line after a slash names no context` — a division, and a regular expression literal with a quote
 */
internal class MarkupTokenizerTest {
    private val language: TokenizerLanguage =
        assertNotNull(
            PhpStubs.vocabulary.vulnTypes
                .getValue(VulnType.XSS.id)
                .tokenizer,
        )

    private fun contextAfter(text: String): OutputContext? = language.context(language.run(language.start, text))

    private fun assertContext(
        expected: OutputContext?,
        vararg texts: String,
    ) {
        for (text in texts) {
            assertEquals(expected, contextAfter(text), text)
        }
    }

    @Test
    fun `the language declares no target state`() {
        assertEquals(emptySet(), language.targets)
    }

    @Test
    fun `a state names the output context of a value written there`() {
        assertContext(OutputContext.ELEMENT, "", "text", "<p>", "a < b", "<!-- a --> b", "<a title=\"x\">")
        assertContext(OutputContext.ATTRIBUTE_DOUBLE, "<input value=\"", "<a href=\"java", "<script type=\"")
        assertContext(OutputContext.ATTRIBUTE_SINGLE, "<a title='", "<a href='", "<script type='")
        assertContext(OutputContext.ATTRIBUTE_UNQUOTED, "<a title=", "<a title=x", "<a href=x", "<script type=x")
        assertContext(null, "<", "<a", "<a ti", "<a title=\"x\"", "<!-- ", "</p", "<!DOCTYPE html")
    }

    @Test
    fun `a script start tag opens a script block that its end tag closes`() {
        assertContext(
            OutputContext.SCRIPT,
            "<script>",
            "<SCRIPT>",
            "<script >",
            "<script/>",
            """<script type="text/javascript">""",
            """<script type='module' defer>""",
            """<script type=module>""",
            """<script async data-src="a.js">""",
            "<p>text</p><script>var a = 1;",
            "<script>if (a < b) {",
            "<script>if (a <",
            "<script>if (a << 2) {",
            "<script></script><script>",
        )
        assertContext(OutputContext.ELEMENT, "<script></script>", "<script></SCRIPT >", "<script></script/>")
    }

    @Test
    fun `a tag that opens no script block keeps its context`() {
        assertContext(OutputContext.ELEMENT, "<scripts>", "<noscript>", "</script>", "<p script>")
        assertNull(contextAfter("<!-- <script>"))
        assertNull(contextAfter("<script"))
    }

    @Test
    fun `a script start tag after a comment opener takes the end tag that follows it`() {
        val inner = "<script><!--\nw(\"<script src='a.js'></script>"
        assertContext(OutputContext.ATTRIBUTE_DOUBLE, inner, "$inner</script")
        assertContext(OutputContext.SCRIPT, "$inner\");\nvar u = ", "$inner\");\n//--></script")
        assertContext(
            OutputContext.ELEMENT,
            "$inner\");\n//--></script>",
            "$inner</script>",
            "$inner\");\n//--><script></script>",
            "<script><!--\nvar u = 1;</script>",
            "<script><!--\nw(\"<scripts></script>",
            "<script>w(\"<script></script>",
            "<script>w(\"<!-<script></script>",
        )
    }

    @Test
    fun `the text of a raw text element holds no tag but its own end tag`() {
        for (name in listOf("iframe", "noembed", "noframes", "noscript", "style", "textarea", "title", "xmp")) {
            val inside = "<$name rows=\"2\">The <script> element <b title=\""
            assertContext(OutputContext.ELEMENT, inside, "$inside</b>", "$inside</${name}s><b x=\"")
            assertContext(null, "$inside</$name")
            for (end in listOf("</$name>", "</${name.uppercase()} x>")) {
                assertContext(OutputContext.ATTRIBUTE_DOUBLE, "$inside$end<b title=\"")
                assertContext(OutputContext.SCRIPT, "$inside$end<script>")
            }
        }
        assertContext(OutputContext.ELEMENT, "<title></textarea><b title=\"", "<p>The <b> element</p>")
    }

    @Test
    fun `an element in svg content is an ordinary one whatever its name`() {
        val names = listOf("iframe", "noembed", "noframes", "noscript", "script", "style", "textarea", "title", "xmp")
        for (name in names + "g") {
            for (start in listOf("<svg>", "<SVG width=\"1\">", "<svg/>", "<svg><path d=\"M0\"/>")) {
                assertContext(OutputContext.ELEMENT, "$start<$name>")
                assertContext(OutputContext.ATTRIBUTE_DOUBLE, "$start<$name><b title=\"", "$start<$name id=\"")
            }
        }
        assertContext(null, "<svg></g title=\">")
    }

    @Test
    fun `the end tag of an svg element without such elements returns to HTML`() {
        for (end in listOf("</svg>", "</SVG >", "</g></svg>")) {
            assertContext(OutputContext.SCRIPT, "<svg><g>$end<script>var a = ")
            assertContext(OutputContext.ELEMENT, "<svg><g>$end<title><b title=\"")
        }
        assertContext(OutputContext.ATTRIBUTE_DOUBLE, "<svg></svgs><title><b title=\"")
    }

    @Test
    fun `after an element that can hold HTML in svg content every element is an ordinary one`() {
        val undecided =
            listOf(
                "<svg><title>t</title></svg>",
                "<svg><desc></svg></desc>",
                "<svg><foreignObject><p></p></foreignObject></svg>",
                "<svg><svg></svg></svg>",
                "<svg><![CDATA[</svg>]]>",
                "<math>",
                "<math display=\"block\"><mi>x</mi></math>",
            )
        for (start in undecided) {
            assertContext(OutputContext.ATTRIBUTE_DOUBLE, "$start<title><b title=\"", "$start</p x=\"><b title=\"")
            assertContext(OutputContext.ELEMENT, "$start<script>var a = '", "$start</b title=\">")
        }
    }

    @Test
    fun `an end tag ends after its quoted attribute values`() {
        assertContext(null, "</b title=\">", "</b title='>", "<title></title x=\"a>")
        val ended = arrayOf("</b title=\">\">", "</b title='>'>", "</b title=>", "</b title=a\">", "</b/x>")
        assertContext(OutputContext.ELEMENT, *ended)
    }

    @Test
    fun `a quoted string literal reads as the attribute value in the same quotes`() {
        assertContext(
            OutputContext.ATTRIBUTE_DOUBLE,
            """<script>var a = """",
            """<script>var a = "it's """,
            """<script>var a = "a\"b """,
            """<script>var a = "a\\\"b """,
            """<script>w("</p>""",
            """<script>w("</scripts>""",
            """<script>w("a <""",
            "<script>var a = \"a\\\nb",
            "<script>var a = \"a\\\r\nb",
        )
        assertContext(
            OutputContext.ATTRIBUTE_SINGLE,
            """<script>var a = '""",
            """<script>var a = 'say "x" """,
            """<script>var a = 'a\'b """,
            """<script>var a = "x", b = '""",
            """<script>w('<a href="""",
        )
        assertNull(contextAfter("""<script>var a = "a\"""), "after an escape")
    }

    @Test
    fun `the end of a string literal returns to script code`() {
        assertContext(
            OutputContext.SCRIPT,
            """<script>var a = "x"; var b = """,
            """<script>var a = 'x'; var b = """,
            """<script>var a = "x\\"; var b = """,
            "<script>var a = \"x\nvar b = ",
            "<script>var a = 'x\rvar b = ",
        )
    }

    @Test
    fun `a template literal and a comment are script code whose quotes open no string`() {
        assertContext(
            OutputContext.SCRIPT,
            "<script>var a = `",
            "<script>var a = `it's ",
            "<script>var a = `a\\`b ",
            "<script>var a = `a\nb ",
            "<script>var a = `it's`; var b = ",
            "<script>// it's ",
            "<script>// it's\nvar a = ",
            "<script>/* it's ",
            "<script>/* it's **",
            "<script>/* it's **/ var a = ",
        )
    }

    @Test
    fun `a script end tag closes the block from every state`() {
        for (inside in listOf("", "\"", "'", "`", "// ", "/* ", "/* *", "1 / 2", "\"\\", "'\\", "`\\", "a <", "\"<")) {
            assertContext(OutputContext.ELEMENT, "<script>$inside</script>", "<script>$inside</SCRIPT x>")
        }
    }

    @Test
    fun `the rest of a line after a slash names no context`() {
        assertContext(null, "<script>var a = 100 / ", "<script>var a = /[\"']/; var b = ")
        assertContext(OutputContext.SCRIPT, "<script>var a = /[\"']/;\nvar b = ")
    }
}
