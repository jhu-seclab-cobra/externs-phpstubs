/**
 * Replacement declarations in the bundled lookup.
 * - `only replacement counts declare integer outputs` checks the owner, position, name and type of each write.
 */
package edu.jhu.cobra.externs.phpstubs

import edu.jhu.cobra.commons.phpmodels.DeclaredType
import kotlin.test.Test
import kotlin.test.assertEquals

internal class ReplacementCountTest {
    @Test
    fun `only replacement counts declare integer outputs`() {
        val outputs =
            PhpStubs.functions.flatMap { record ->
                record.callableSignature?.params.orEmpty().mapIndexedNotNull { position, param ->
                    val type = param.writes ?: return@mapIndexedNotNull null
                    assertEquals("count", param.name)
                    assertEquals(DeclaredType("int"), type)
                    record.subject.name to position
                }
            }
        assertEquals(
            listOf(
                "preg_filter" to 4,
                "preg_replace" to 4,
                "preg_replace_callback" to 4,
                "str_ireplace" to 3,
                "str_replace" to 3,
            ),
            outputs.sortedBy { it.first },
        )
    }
}
