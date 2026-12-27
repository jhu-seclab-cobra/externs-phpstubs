package edu.jhu.cobra.externs.phpstubs

import edu.jhu.cobra.commons.phpmodels.FunctionSubject
import edu.jhu.cobra.commons.phpmodels.Port
import edu.jhu.cobra.commons.phpmodels.Verification
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/**
 * Tests for [BuiltinLookup.rootOf]: the root of the document set whose entry in force states a fact.
 *
 * - `every bundled fact names a mounted root` — verifies each fact kind of every record through the companion
 * - `a replaced unit names the set that replaces it` — verifies one classpath set over the bundled sets, by unit
 * - `a set that repeats an equal fact is the one named` — verifies the entry in force decides, not the first statement
 * - `a set of lower rank is not named` — verifies rank beats mount order
 * - `facts under two conditions name their own sets` — verifies the condition is part of the key
 * - `a fact the lookup does not hold has no root` — verifies a replaced fact and a fact of an unknown subject
 * - `a lookup without sets names none` — verifies the default of the interface
 */
internal class FactRootTest {
    private val flow = FlowFact(FunctionSubject("strlen"), null, Port.Argument(0), Port.Return)

    @Test
    fun `every bundled fact names a mounted root`() {
        val roots =
            with(PhpStubs) { listOf(sinkFacts, sourceFacts, sanitizerFacts, flows, characters, returns, throws) }
                .map { facts -> facts.mapTo(sortedSetOf<String>()) { assertNotNull(PhpStubs.rootOf(it), "$it") } }
        assertEquals(setOf("/models/", "/taint-rules/", "/taint/", "/value-rules/"), roots.flatten().toSet())
        val readfile = assertNotNull(PhpStubs.function("readfile"))
        assertEquals(setOf("/taint-rules/"), readfile.sinkFacts.map { PhpStubs.rootOf(it) }.toSet())
        assertEquals("/value-rules/", PhpStubs.rootOf(flow))
    }

    @Test
    fun `a replaced unit names the set that replaces it`() {
        val extended = PhpStubs.with("/consumer-test/")
        val added = assertNotNull(extended.function("consumer_only"))
        assertEquals("/consumer-test/", extended.rootOf(added.sinkFacts.single()))
        val strlen = assertNotNull(extended.function("strlen"))
        assertEquals("/consumer-test/", extended.rootOf(strlen.returns.single()))
        val readfile = assertNotNull(extended.function("readfile"))
        assertEquals("/taint-rules/", extended.rootOf(readfile.sinkFacts.first()))
    }

    @Test
    fun `a set that repeats an equal fact is the one named`(
        @TempDir dir: Path,
    ) {
        Files.writeString(dir.resolve("index.txt"), "models.yaml\n")
        Files.writeString(
            dir.resolve("models.yaml"),
            "- subject: {function: strlen}\n  returns: num\n  propagation: [{from: argument(0), to: return}]\n",
        )
        val extended = PhpStubs.with(dir)
        assertEquals(PhpStubs.function("strlen")?.flows, extended.function("strlen")?.flows)
        assertEquals("$dir/", extended.rootOf(flow))
        assertEquals("/value-rules/", PhpStubs.rootOf(flow))
    }

    @Test
    fun `a set of lower rank is not named`() {
        val extended = PhpStubs.with("/consumer-generated/")
        assertEquals("/value-rules/", extended.rootOf(flow))
    }

    @Test
    fun `facts under two conditions name their own sets`() {
        val plain = "- subject: {function: f}\n  returns: str\n"
        val conditional = "- subject: {function: f}\n  when: [1]\n  returns: str\n"
        val lookup =
            PhpStubs(
                listOf(
                    TestSets.mount(0, Verification.MANUAL, plain),
                    TestSets.mount(1, Verification.MANUAL, conditional, vocabulary = null),
                ),
            )
        val roots = lookup.returns.associate { (it.condition == null) to lookup.rootOf(it) }
        assertEquals(mapOf(true to "/set-0/", false to "/set-1/"), roots)
    }

    @Test
    fun `a fact the lookup does not hold has no root`() {
        val bundled = assertNotNull(PhpStubs.function("strlen")).returns.single()
        val extended = PhpStubs.with("/consumer-test/")
        assertNotEquals(bundled, extended.function("strlen")?.returns?.single())
        assertNull(extended.rootOf(bundled))
        assertNull(PhpStubs.rootOf(flow.copy(owner = FunctionSubject("no_such_function"))))
    }

    @Test
    fun `a lookup without sets names none`() {
        val plain =
            object : BuiltinLookup by PhpStubs {
                override fun rootOf(fact: Fact): String? = super.rootOf(fact)
            }
        assertNull(plain.rootOf(flow))
    }
}
