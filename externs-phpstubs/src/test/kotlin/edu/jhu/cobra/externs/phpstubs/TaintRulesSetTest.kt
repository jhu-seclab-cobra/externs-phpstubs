package edu.jhu.cobra.externs.phpstubs

import edu.jhu.cobra.commons.phpmodels.ArgPattern
import edu.jhu.cobra.commons.phpmodels.ArgumentCheck
import edu.jhu.cobra.commons.phpmodels.CharacterClass
import edu.jhu.cobra.commons.phpmodels.DeclaredType
import edu.jhu.cobra.commons.phpmodels.DocumentSetLoader
import edu.jhu.cobra.commons.phpmodels.FunctionSubject
import edu.jhu.cobra.commons.phpmodels.MethodSubject
import edu.jhu.cobra.commons.phpmodels.ModelEntry
import edu.jhu.cobra.commons.phpmodels.ModelSubject
import edu.jhu.cobra.commons.phpmodels.OutputContext
import edu.jhu.cobra.commons.phpmodels.Port
import edu.jhu.cobra.commons.phpmodels.SignatureInfo
import edu.jhu.cobra.commons.phpmodels.SourceKindId
import edu.jhu.cobra.commons.phpmodels.VariableSubject
import edu.jhu.cobra.commons.phpmodels.VocabularyException
import edu.jhu.cobra.commons.phpmodels.VocabularyMappingLoader
import edu.jhu.cobra.commons.phpmodels.VulnTypeId
import edu.jhu.cobra.commons.value.BoolVal
import edu.jhu.cobra.commons.value.IntVal
import edu.jhu.cobra.commons.value.StrVal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Tests for the hand-maintained taint rules set rooted at [StubResources.TAINT_RULES].
 *
 * - `taint rules set loads only over the taint vocabulary` — verifies the set's names resolve through the taint set's context
 * - `taint rules set declares its own additions` — verifies xpath, scheme, redirect, external, path
 *   and the policy rows
 * - `every taint rules entry is an unsigned entry with exactly one taint section` — verifies the shape rule
 * - `no rules unit repeats a taint unit` — verifies each (subject, condition, section) differs from the taint set's
 * - `a taint rules sink over a taint subject adds to psalm's ports` — verifies restated entries, conditional ones
 *   included, are strict supersets
 * - `sinks follow the Argus lists` — verifies representative sinks per vulnerability type
 * - `no phar file function sinks unserialize` — verifies no sink point carries the unserialize vulnerability type
 * - `a deleted sink entry leaves psalm's points in the merged record` — verifies the merge keeps psalm's file sink and adds no unserialize
 * - `eval sinks keep only what PHP 8_5_11 evaluates` — verifies the eval construct stays and the removed eval paths are absent
 * - `curl keeps its request sink at the configuring call` — verifies the curl_setopt request sink
 * - `checks state type predicates and character checks` — verifies the type set, the class, and the covered kinds of representative checks
 * - `strip_tags covers its result only in element content` — verifies the merged record's one fact lists the element
 *   context, and an HTML encoder lists none
 * - `filter_var covers the kinds its numeric results cannot carry` — verifies the kinds per filter and `options`, that
 *   `html` of a validating filter lists every output context, that the rows restate psalm's kinds, that the character
 *   filters leave out `sql`, and that an omitted `options` is 0
 * - `a digest covers its result only in hex form` — verifies each digest's sanitizer facts require `binary` false, its declared default
 * - `sanitizers and sources name the added escapes and source kinds` — verifies representative entries
 * - `a constructor that fetches or reads at construction is a sink`
 *   verifies the SoapClient, SimpleXMLElement and finfo constructor facts, their ports, kinds and condition
 * - `a document loader sinks the path or URL it opens`
 *   verifies the argument 0 `ssrf` and `file` facts of each loader, and that the merged record carries them
 * - `a builtin that reads a schema or WSDL sinks the URL it requests`
 *   verifies the argument 0 `ssrf` fact alone of each such builtin, and that the merged record carries it
 * - `a Location header line is a redirect sink` — verifies the `header` entry's Caseless prefix condition, its two
 *   points, and the merged record's unconditional `headeri` fact beside the conditional `openredirect` fact
 * - `the psalm mapping translates the additions` — verifies the bundled mapping covers
 *   xpath, scheme, redirect, external and path
 */
internal class TaintRulesSetTest {
    private val taint by lazy { DocumentSetLoader.load(StubResources.opener(StubResources.TAINT)) }
    private val rules by lazy { DocumentSetLoader.load(StubResources.opener(StubResources.TAINT_RULES), taint.vocabulary) }

    private val unconditional: Map<ModelSubject, ModelEntry> by lazy {
        rules.entries.filter { it.condition == null }.associateBy { it.subject }
    }

    @Test
    fun `taint rules set loads only over the taint vocabulary`() {
        assertFailsWith<VocabularyException> { DocumentSetLoader.load(StubResources.opener(StubResources.TAINT_RULES)) }
        assertTrue(rules.entries.isNotEmpty())
    }

    @Test
    fun `taint rules set declares its own additions`() {
        val additions = setOf(VulnTypeId("xpath"), VulnTypeId("scheme"), VulnTypeId("redirect"))
        assertEquals(additions, rules.vocabulary.vulnTypes.keys)
        assertEquals(setOf(SourceKindId("external"), SourceKindId("path")), rules.vocabulary.sourceKinds.keys)
        val bySourceKind = rules.policy.associate { it.sourceKind to it.enables }
        assertEquals(additions, bySourceKind.getValue(SourceKindId("input")))
        val external = bySourceKind.getValue(SourceKindId("external"))
        assertTrue(external.containsAll(taint.policy.single().enables))
        assertTrue(external.containsAll(additions))
        assertEquals(external - VulnTypeId("scheme"), bySourceKind.getValue(SourceKindId("path")))
    }

    @Test
    fun `every taint rules entry is an unsigned entry with exactly one taint section`() {
        for (entry in rules.entries) {
            assertNull(entry.signature, "${entry.subject}")
            assertNull(entry.body.returns, "${entry.subject}")
            val sections = listOfNotNull(entry.body.sources, entry.body.sinks, entry.body.sanitizers)
            assertEquals(1, sections.size, "${entry.subject}")
        }
    }

    @Test
    fun `no rules unit repeats a taint unit`() {
        val psalm = taint.entries.associateBy { it.subject to it.condition }
        for (entry in rules.entries) {
            val other = psalm[entry.subject to entry.condition] ?: continue
            entry.body.sinks?.let { assertNotEquals(other.body.sinks, it, "${entry.subject}") }
            entry.body.sanitizers?.let { assertNotEquals(other.body.sanitizers, it, "${entry.subject}") }
            entry.body.sources?.let { assertNotEquals(other.body.sources, it, "${entry.subject}") }
        }
    }

    @Test
    fun `a taint rules sink over a taint subject adds to psalm's ports`() {
        val psalm = taint.entries.filter { it.body.sinks != null }.associateBy { it.subject }
        val restated = rules.entries.filter { it.body.sinks != null && psalm[it.subject] != null }
        assertTrue(restated.any { it.condition != null })
        for (entry in restated) {
            val base = psalm.getValue(entry.subject).body.sinks!!
            assertTrue(entry.body.sinks!!.containsAll(base), "${entry.subject}")
        }
        assertEquals(
            setOf(Port.Argument(0) to "html", Port.Argument(0) to "ssrf", Port.Argument(0) to "file"),
            sinksOf(FunctionSubject("readfile")),
        )
    }

    @Test
    fun `sinks follow the Argus lists`() {
        assertEquals(setOf(Port.Argument(4) to "shell"), sinksOf(FunctionSubject("mail")))
        assertEquals(setOf(Port.Argument(0) to "html", Port.Argument(0) to "scheme"), sinksOf(FunctionSubject("echo")))
        assertEquals(setOf(Port.Argument(0) to "html", Port.Argument(0) to "scheme"), sinksOf(FunctionSubject("print")))
        assertEquals(setOf(Port.Argument(0) to "html", Port.Argument(1) to "html"), sinksOf(FunctionSubject("class_alias")))
        assertEquals(setOf(Port.Argument(0) to "eval"), sinksOf(FunctionSubject("eval")))
        assertEquals(setOf(Port.Argument(0) to "include"), sinksOf(FunctionSubject("require_once")))
        assertEquals(setOf(Port.Argument(1) to "callable"), sinksOf(FunctionSubject("usort")))
        assertEquals(setOf(Port.Argument(0) to "xpath"), sinksOf(MethodSubject("DOMXPath", "query")))
        assertEquals(setOf(Port.Argument(0) to "sql"), sinksOf(MethodSubject("SQLite3", "querySingle")))
        assertEquals(setOf(Port.Argument(1) to "ldap"), sinksOf(FunctionSubject("ldap_bind")))
        assertNull(unconditional[MethodSubject("Phar", "__construct")])
        assertEquals(setOf(Port.Argument(0) to "file"), sinksOf(FunctionSubject("scandir")))
        assertNull(unconditional.getValue(FunctionSubject("curl_exec")).body.sinks)
        assertNull(unconditional[MethodSubject("SplFileObject", "fpassthru")])
    }

    @Test
    fun `a constructor that fetches or reads at construction is a sink`() {
        fun facts(spelling: String) = assertNotNull(PhpStubs.method(spelling), spelling).sinkFacts

        assertEquals(setOf(Port.Argument(0) to "ssrf"), sinksOf(MethodSubject("SoapClient", "__construct")))
        assertEquals(setOf(Port.Argument(1) to "file"), sinksOf(MethodSubject("finfo", "__construct")))
        for (spelling in listOf("SoapClient::__construct", "finfo::__construct")) {
            assertNull(facts(spelling).single().condition, spelling)
        }
        assertEquals(
            setOf(Port.Argument(0) to "ssrf", Port.Argument(0) to "file"),
            sinksOf(rules.entries.single { it.subject == MethodSubject("SimpleXMLElement", "__construct") }),
        )
        val dataIsUrl = facts("SimpleXMLElement::__construct")
        assertEquals(listOf(Port.Argument(0), Port.Argument(0)), dataIsUrl.map { it.port })
        assertEquals(setOf(VulnType.SSRF.id, VulnType.PATHTRAV.id), dataIsUrl.map { it.vulnType }.toSet())
        val condition = assertNotNull(dataIsUrl.map { it.condition }.toSet().single())
        assertEquals(ArgPattern(listOf(null, null, BoolVal(true))), condition)
        val data = StrVal("u")
        assertEquals(true, condition.matches(listOf(data, IntVal(0), BoolVal(true))))
        assertEquals(false, condition.matches(listOf(data)))
        assertEquals(false, condition.matches(listOf(data, IntVal(0), BoolVal(false))))
    }

    @Test
    fun `a document loader sinks the path or URL it opens`() {
        val functions = listOf("simplexml_load_file", "tidy_parse_file", "tidy_repair_file")
        val methods =
            listOf(
                "Dom\\HTMLDocument" to "createFromFile",
                "DOMDocument" to "load",
                "DOMDocument" to "loadHTMLFile",
                "XMLReader" to "fromUri",
                "XMLReader" to "open",
                "tidy" to "__construct",
                "tidy" to "parseFile",
                "tidy" to "repairFile",
            )
        val fact = setOf(Port.Argument(0) to "ssrf", Port.Argument(0) to "file")

        fun assertLoader(
            subject: ModelSubject,
            merged: List<SinkFact>,
            label: String,
        ) {
            assertEquals(fact, sinksOf(subject), label)
            assertEquals(setOf(VulnType.SSRF.id, VulnType.PATHTRAV.id), merged.map { it.vulnType }.toSet(), label)
            assertEquals(setOf(Port.Argument(0)), merged.map { it.port }.toSet(), label)
            assertNull(merged.firstNotNullOfOrNull { it.condition }, label)
        }
        for (name in functions) {
            val merged = assertNotNull(PhpStubs.function(name), name).sinkFacts
            assertLoader(FunctionSubject(name), merged, name)
        }
        for ((owner, name) in methods) {
            val spelling = "$owner::$name"
            val merged = assertNotNull(PhpStubs.method(spelling), spelling).sinkFacts
            assertLoader(MethodSubject(owner, name), merged, spelling)
        }
    }

    @Test
    fun `a builtin that reads a schema or WSDL sinks the URL it requests`() {
        val methods =
            listOf(
                "DOMDocument" to "relaxNGValidate",
                "DOMDocument" to "schemaValidate",
                "XMLReader" to "setRelaxNGSchema",
                "XMLReader" to "setSchema",
                "SoapServer" to "__construct",
            )
        for ((owner, name) in methods) {
            val spelling = "$owner::$name"
            assertEquals(setOf(Port.Argument(0) to "ssrf"), sinksOf(MethodSubject(owner, name)), spelling)
            val merged = assertNotNull(PhpStubs.method(spelling), spelling).sinkFacts
            assertEquals(listOf(VulnType.SSRF.id), merged.map { it.vulnType }, spelling)
            assertEquals(listOf(Port.Argument(0)), merged.map { it.port }, spelling)
            assertNull(merged.firstNotNullOfOrNull { it.condition }, spelling)
        }
    }

    @Test
    fun `a Location header line is a redirect sink`() {
        val entry = rules.entries.single { it.subject == FunctionSubject("header") }
        assertEquals(ArgPattern(listOf(null), mapOf(0 to "Location:")), entry.condition)
        assertEquals(setOf(Port.Argument(0) to "header", Port.Argument(0) to "redirect"), sinksOf(entry))
        val merged = assertNotNull(PhpStubs.function("header")).sinkFacts
        val byType = merged.groupBy({ it.vulnType }, { it.condition })
        assertTrue(null in byType.getValue(VulnType.HEADERI.id))
        assertEquals(listOf(entry.condition), byType.getValue(VulnType.OPENREDIRECT.id))
        val condition = assertNotNull(entry.condition)
        assertEquals(true, condition.matches(listOf(StrVal("location: /a"))))
        assertEquals(false, condition.matches(listOf(StrVal("X-To: /a"))))
    }

    @Test
    fun `no phar file function sinks unserialize`() {
        for (entry in rules.entries) {
            val kinds =
                entry.body.sinks
                    .orEmpty()
                    .map { it.vulnType.id }
            assertFalse("unserialize" in kinds, "${entry.subject}")
        }
    }

    @Test
    fun `a deleted sink entry leaves psalm's points in the merged record`() {
        for (name in listOf("unlink")) {
            val sinks = assertNotNull(PhpStubs.function(name), name).sinkFacts
            assertEquals(setOf(VulnType.PATHTRAV.id), sinks.map { it.vulnType }.toSet(), name)
        }
        assertTrue(assertNotNull(PhpStubs.function("file_exists")).sinkFacts.isEmpty())
    }

    @Test
    fun `eval sinks keep only what PHP 8_5_11 evaluates`() {
        assertEquals(setOf(Port.Argument(0) to "eval"), sinksOf(FunctionSubject("eval")))
        for (name in listOf("preg_replace", "assert", "mb_ereg_replace", "mb_eregi_replace")) {
            assertNull(unconditional[FunctionSubject(name)], name)
        }
    }

    @Test
    fun `curl keeps its request sink at the configuring call`() {
        val setopt = taint.entries.single { it.subject == FunctionSubject("curl_setopt") && it.condition == null }
        assertTrue((Port.Argument(2) to "ssrf") in sinksOf(setopt))
        assertTrue(assertNotNull(PhpStubs.function("curl_setopt")).sinkFacts.isNotEmpty())
        assertNull(unconditional.getValue(FunctionSubject("curl_exec")).body.sinks)
    }

    @Test
    fun `strip_tags covers its result only in element content`() {
        val record = assertNotNull(PhpStubs.record(FunctionSubject("strip_tags")))
        val fact = record.sanitizerFacts.single()
        assertEquals(setOf(VulnType.XSS.id), fact.vulnTypes)
        assertEquals(setOf(OutputContext.ELEMENT), fact.contexts)
        assertNull(assertNotNull(PhpStubs.record(FunctionSubject("htmlspecialchars"))).sanitizerFacts.single().contexts)
    }

    @Test
    fun `filter_var covers the kinds its numeric results cannot carry`() {
        val filterVar = FunctionSubject("filter_var")
        val casts = sanitizersOf(FunctionSubject("intval"))
        val rows = rules.entries.filter { it.subject == filterVar }.associateBy { it.condition }
        val kinds = rows.entries.associate { (condition, row) -> filterAndOptions(condition) to sanitizersOf(row) }
        val expected =
            buildMap {
                for (filter in listOf(257L, 258L, 259L)) {
                    put(listOf(filter), setOf("html"))
                    put(listOf(filter, 0L), casts)
                    put(listOf(filter, FILTER_NULL_ON_FAILURE), casts)
                }
                for (filter in listOf(519L, 520L)) {
                    put(listOf(filter), setOf("html", "scheme"))
                    put(listOf(filter, 0L), casts - "sql")
                }
                val readAsName = setOf("callable", "include", "ssrf", "file", "xpath")
                for (flags in 4096L..28672L step 4096L) put(listOf(520L, flags), casts - "sql" - readAsName)
            }
        assertEquals(expected, kinds)
        val everyContext = OutputContext.entries.toSet()
        val listing = rows.filterValues { row -> row.body.sanitizers!!.any { it.contexts == everyContext } }
        assertEquals(listOf(257L, 258L, 259L, 519L, 520L).map { listOf(it) }, listing.keys.map(::filterAndOptions))
        for (entry in taint.entries.filter { it.subject == filterVar && it.body.sanitizers != null }) {
            assertTrue(sanitizersOf(rows.getValue(entry.condition)).containsAll(sanitizersOf(entry)), "${entry.condition}")
        }
        val signature = assertNotNull(PhpStubs.record(filterVar)).signature as SignatureInfo.CallableSignature
        assertEquals(IntVal(0), signature.params[2].defaultValue)
    }

    @Test
    fun `a digest covers its result only in hex form`() {
        val binaryPosition = mapOf("md5" to 1, "sha1" to 1, "hash" to 2, "hash_hmac" to 3)
        for ((function, position) in binaryPosition) {
            val record = assertNotNull(PhpStubs.record(FunctionSubject(function)), function)
            val parameter = (record.signature as SignatureInfo.CallableSignature).params[position]
            assertEquals("binary", parameter.name, function)
            assertEquals(BoolVal(false), parameter.defaultValue, function)
            assertTrue(record.sanitizerFacts.isNotEmpty(), function)
            for (fact in record.sanitizerFacts) {
                val condition = assertNotNull(fact.condition, function)
                assertEquals(listOf(position), condition.positions, function)
                assertEquals(BoolVal(false), condition.expected[position], function)
            }
        }
    }

    @Test
    fun `sanitizers and sources name the added escapes and source kinds`() {
        assertEquals(setOf("shell"), sanitizersOf(FunctionSubject("escapeshellarg")))
        assertEquals(setOf("html"), sanitizersOf(FunctionSubject("htmlspecialchars")))
        assertEquals(setOf("html", "scheme", "redirect"), sanitizersOf(FunctionSubject("rawurlencode")))
        assertTrue("redirect" !in sanitizersOf(FunctionSubject("base64_encode")))
        assertTrue("redirect" in sanitizersOf(FunctionSubject("bin2hex")))
        assertEquals(setOf("file"), sanitizersOf(FunctionSubject("basename")))
        assertTrue(sanitizersOf(FunctionSubject("intval")).containsAll(listOf("sql", "html", "shell", "xpath", "scheme")))
        assertEquals(setOf("input", "path"), sourcesOf(VariableSubject("_SERVER")))
        assertEquals(setOf("input"), sourcesOf(FunctionSubject("getallheaders")))
        assertNull(unconditional[VariableSubject("_ENV")])
        assertEquals(setOf("external"), sourcesOf(FunctionSubject("getenv")))
        assertEquals(setOf("external"), sourcesOf(MethodSubject("PDOStatement", "fetchAll")))
        assertNull(unconditional[VariableSubject("_GET")])
    }

    @Test
    fun `checks state type predicates and character checks`() {
        assertEquals(ArgumentCheck(Port.Argument(0), BoolVal(true), types = DeclaredType("int")), checkOf("is_int"))
        assertEquals(DeclaredType("int|float|string|bool"), checkOf("is_scalar").types)
        assertEquals(ArgumentCheck(Port.Argument(0), BoolVal(true), CharacterClass("[0-9]")), checkOf("ctype_digit"))
        assertTrue(sanitizersOf(FunctionSubject("ctype_digit")).containsAll(listOf("sql", "shell", "include")))
        assertFalse("shell" in sanitizersOf(FunctionSubject("is_numeric")))
        val numeric = assertNotNull(checkOf("is_numeric").within)
        assertTrue("-1.5E+3 INF\u000B".all { numeric.contains(it.code) })
        assertFalse(numeric.contains('x'.code))
    }

    @Test
    fun `the psalm mapping translates the additions`() {
        val context = DocumentSetLoader.load(StubResources.opener(StubResources.VOCABULARY)).vocabulary
        val mapping = TaintRulesSetTest::class.java.getResourceAsStream(StubResources.PSALM_MAPPING)!!.use(VocabularyMappingLoader::load)
        val mapped = DocumentSetLoader.load(StubResources.opener(StubResources.TAINT_RULES), context, mapping)
        val bySubject = mapped.entries.filter { it.condition == null }.associateBy { it.subject }
        assertEquals(setOf(Port.Argument(0) to "xpathi"), sinksOf(bySubject.getValue(MethodSubject("DOMXPath", "query"))))
        assertEquals(
            setOf(Port.Argument(0) to "xss", Port.Argument(0) to "schemei"),
            sinksOf(bySubject.getValue(FunctionSubject("echo"))),
        )
        assertEquals(
            setOf(Port.Argument(0) to "xss", Port.Argument(0) to "schemei"),
            sinksOf(bySubject.getValue(FunctionSubject("print"))),
        )
        assertEquals(setOf(Port.Argument(4) to "cmdi"), sinksOf(bySubject.getValue(FunctionSubject("mail"))))
        val getenv =
            bySubject
                .getValue(FunctionSubject("getenv"))
                .body.sources!!
                .single()
        assertEquals(setOf(SourceKindId("external-input")), getenv.sourceKinds)
        val external = mapped.policy.single { it.sourceKind == SourceKindId("external-input") }
        val libraryTypes = setOf(VulnType.NOSQLI.id, VulnType.TEMPLATEI.id)
        assertEquals(VulnType.entries.map { it.id }.toSet() - libraryTypes, external.enables)
        val location = mapped.entries.single { it.subject == FunctionSubject("header") }
        assertEquals(setOf(Port.Argument(0) to "headeri", Port.Argument(0) to "openredirect"), sinksOf(location))
        assertNotNull(mapped.policy.singleOrNull { it.sourceKind == SourceKindId("user-input") })
        val path = mapped.policy.single { it.sourceKind == SourceKindId("server-path") }
        assertEquals(external.enables - VulnType.SCHEMEI.id, path.enables)
    }

    private fun sinksOf(subject: ModelSubject): Set<Pair<Port.Sink, String>> = sinksOf(unconditional.getValue(subject))

    private fun sinksOf(entry: ModelEntry): Set<Pair<Port.Sink, String>> =
        entry.body.sinks!!
            .map { it.port to it.vulnType.id }
            .toSet()

    private fun checkOf(function: String): ArgumentCheck =
        assertNotNull(
            unconditional
                .getValue(FunctionSubject(function))
                .body.sanitizers
                ?.single()
                ?.check,
        )

    // The integers a `filter_var` condition requires at `filter` and, when it reads it, at `options`.
    private fun filterAndOptions(condition: ArgPattern?): List<Long> =
        assertNotNull(condition).expected.drop(1).map { (it as IntVal).core }

    private fun sanitizersOf(subject: ModelSubject): Set<String> = sanitizersOf(unconditional.getValue(subject))

    private fun sanitizersOf(entry: ModelEntry): Set<String> =
        entry.body.sanitizers!!
            .flatMap { decl -> decl.vulnTypes.map { it.id } }
            .toSet()

    private fun sourcesOf(subject: ModelSubject): Set<String> =
        unconditional
            .getValue(subject)
            .body.sources!!
            .flatMap { decl -> decl.sourceKinds.map { it.id } }
            .toSet()

    private companion object {
        const val FILTER_NULL_ON_FAILURE = 134217728L
    }
}
