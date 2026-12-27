package edu.jhu.cobra.externs.phpstubs

import edu.jhu.cobra.commons.phpmodels.ArgPattern
import edu.jhu.cobra.commons.phpmodels.ClassConstantSubject
import edu.jhu.cobra.commons.phpmodels.ClassSubject
import edu.jhu.cobra.commons.phpmodels.ConstantSubject
import edu.jhu.cobra.commons.phpmodels.FunctionSubject
import edu.jhu.cobra.commons.phpmodels.MethodSubject
import edu.jhu.cobra.commons.phpmodels.ModelEntry
import edu.jhu.cobra.commons.phpmodels.ModelSubject
import edu.jhu.cobra.commons.phpmodels.OperationSubject
import edu.jhu.cobra.commons.phpmodels.PolicyRow
import edu.jhu.cobra.commons.phpmodels.Precedence
import edu.jhu.cobra.commons.phpmodels.PropertySubject
import edu.jhu.cobra.commons.phpmodels.SetProvenance
import edu.jhu.cobra.commons.phpmodels.TaintPolicy
import edu.jhu.cobra.commons.phpmodels.VariableSubject
import edu.jhu.cobra.commons.phpmodels.Verification
import edu.jhu.cobra.commons.phpmodels.Vocabulary
import java.util.EnumMap

/** The six override units one entry can state; an entry's unit is replaced whole. */
internal enum class OverrideUnit { SIGNATURE, VALUE, SOURCES, SINKS, SANITIZERS, THROWS }

/**
 * One entry as mounted: its set's position, verification rank and stated provenance, and its extension when
 * derived.
 */
private data class Mounted(
    val position: Int,
    val rank: Int,
    val provenance: SetProvenance?,
    val entry: ModelEntry,
    val extension: String?,
)

// Per condition and unit, the mounted entry in force.
private typealias Slots = LinkedHashMap<ArgPattern?, EnumMap<OverrideUnit, Mounted>>

/**
 * The fold of every mount into the entry in force for each (subject, condition, unit) key, and the records
 * built from it. Built once per mount sequence and immutable: one map per declaration kind in Mount Order of
 * each subject's first mounted entry, whatever its rank, and the seven fact lists in record order.
 */
internal class SetMerge private constructor(
    val vocabulary: Vocabulary,
    val policy: TaintPolicy,
    private val mounted: List<Mounted>,
) {
    // Folded again on demand: only positionOf reads it.
    private val inForce by lazy { fold(mounted) }
    private val all = LinkedHashMap<ModelSubject, BuiltinRecord<ModelSubject>>()
    val functions = LinkedHashMap<FunctionSubject, BuiltinRecord<FunctionSubject>>()
    val functionNames = BuiltinNameTrie<FunctionSubject>()
    val classNames = BuiltinNameTrie<ClassSubject>()

    // Keyed by declaration subject, then by class alias: a record with aliases appears under several keys.
    val classes = LinkedHashMap<ClassSubject, BuiltinRecord<ClassSubject>>()
    val methods = LinkedHashMap<MethodSubject, BuiltinRecord<MethodSubject>>()
    val constants = LinkedHashMap<ConstantSubject, BuiltinRecord<ConstantSubject>>()
    val classConstants = LinkedHashMap<ClassConstantSubject, BuiltinRecord<ClassConstantSubject>>()
    val properties = LinkedHashMap<PropertySubject, BuiltinRecord<PropertySubject>>()
    val variables = LinkedHashMap<VariableSubject, BuiltinRecord<VariableSubject>>()

    val records: Map<ModelSubject, BuiltinRecord<ModelSubject>> get() = all

    val sinkFacts: List<SinkFact> by lazy { all.values.flatMap { it.sinkFacts } }
    val sourceFacts: List<SourceFact> by lazy { all.values.flatMap { it.sourceFacts } }
    val sanitizerFacts: List<SanitizerFact> by lazy { all.values.flatMap { it.sanitizerFacts } }
    val flows: List<FlowFact> by lazy { all.values.flatMap { it.flows } }
    val characters: List<CharactersFact> by lazy { all.values.flatMap { it.characters } }
    val returns: List<ReturnsFact> by lazy { all.values.flatMap { it.returns } }
    val throws: List<ThrowsFact> by lazy { all.values.flatMap { it.throws } }

    /** The position of the mount whose entry in force states [fact], or null for a fact no record holds. */
    fun positionOf(fact: Fact): Int? {
        val held = all[fact.owner]?.facts.orEmpty()
        if (fact !in held) return null
        return inForce.getValue(fact.owner).getValue(fact.condition).getValue(unitOf(fact)).position
    }

    // Builds the record once per subject and stores it under its own kind and under the shared map.
    private fun add(
        subject: ModelSubject,
        slots: Slots,
    ) {
        when (subject) {
            is FunctionSubject -> addFunction(subject, slots)
            is ClassSubject -> addClass(subject, slots)
            is MethodSubject -> methods[subject] = record(subject, slots)
            is ConstantSubject -> constants[subject] = record(subject, slots)
            is ClassConstantSubject -> classConstants[subject] = record(subject, slots)
            is PropertySubject -> properties[subject] = record(subject, slots)
            is VariableSubject -> variables[subject] = record(subject, slots)
            is OperationSubject -> record(subject, slots)
        }
    }

    private fun addFunction(
        subject: FunctionSubject,
        slots: Slots,
    ) {
        val record = record(subject, slots)
        functions[subject] = record
        if (record.signature != null) functionNames.add(record)
    }

    private fun addClass(
        subject: ClassSubject,
        slots: Slots,
    ) {
        val record = record(subject, slots)
        classes[subject] = record
        if (record.signature != null) classNames.add(record)
    }

    // Assembles one record: the unconditional signature, then every fact of every entry in force per condition.
    private fun <S : ModelSubject> record(
        subject: S,
        slots: Slots,
    ): BuiltinRecord<S> {
        val signed = slots[null]?.get(OverrideUnit.SIGNATURE)
        val facts = FactLists()
        for ((condition, units) in slots) {
            for ((unit, item) in units) facts.add(subject, condition, unit, item)
        }
        val record =
            BuiltinRecord(
                subject = subject,
                extension = signed?.extension,
                signature = signed?.entry?.signature,
                returns = facts.returns,
                flows = facts.flows,
                characters = facts.characters,
                sourceFacts = facts.sourceFacts,
                sinkFacts = facts.sinkFacts,
                sanitizerFacts = facts.sanitizerFacts,
                throws = facts.throws,
            )
        all[subject] = record
        return record
    }

    // Keys each class record under the aliases of its signature in force, after every declaration subject is keyed.
    private fun keyClassAliases() {
        val aliased = classes.values.mapNotNull { record -> record.classSignature?.aliases?.let { record to it } }
        for ((record, aliases) in aliased) {
            for (alias in aliases) {
                if (classes.putIfAbsent(ClassSubject.parse(alias), record) != null) {
                    throw StubIndexInvalidException("Class alias '$alias' of '${record.subject}' collides with another class key")
                }
            }
        }
    }

    private class FactLists {
        val returns = ArrayList<ReturnsFact>()
        val flows = ArrayList<FlowFact>()
        val characters = ArrayList<CharactersFact>()
        val sourceFacts = ArrayList<SourceFact>()
        val sinkFacts = ArrayList<SinkFact>()
        val sanitizerFacts = ArrayList<SanitizerFact>()
        val throws = ArrayList<ThrowsFact>()

        fun add(
            owner: ModelSubject,
            condition: ArgPattern?,
            unit: OverrideUnit,
            item: Mounted,
        ) {
            val body = item.entry.body
            when (unit) {
                OverrideUnit.SIGNATURE -> {
                    Unit
                }

                OverrideUnit.VALUE -> {
                    // The assertion requires a set reviewed by hand; a set without provenance ranks as manual only.
                    val effects = body.effects?.takeIf { item.provenance?.verification == Verification.MANUAL }
                    returns += ReturnsFact(owner, condition, body.returns!!, body.callbacks.orEmpty(), effects)
                    body.propagation.orEmpty().mapTo(flows) { FlowFact(owner, condition, it.from, it.to, it.unchanged) }
                    body.characters?.let { characters += CharactersFact(owner, condition, it) }
                }

                OverrideUnit.SOURCES -> {
                    body.sources.orEmpty().mapTo(sourceFacts) { SourceFact(owner, condition, it.sourceKinds, it.at, it.keys) }
                }

                OverrideUnit.SINKS -> {
                    body.sinks.orEmpty().mapTo(sinkFacts) { SinkFact(owner, condition, it.port, it.vulnType) }
                }

                OverrideUnit.SANITIZERS -> {
                    body.sanitizers.orEmpty().mapTo(sanitizerFacts) {
                        SanitizerFact(owner, condition, it.vulnTypes, it.check, it.contexts)
                    }
                }

                OverrideUnit.THROWS -> {
                    throws += ThrowsFact(owner, condition, body.throws!!)
                }
            }
        }
    }

    companion object {
        /**
         * Folds [mounts] in position order under [precedence]: per key the highest-ranked entry is in
         * force and, among equal ranks, the later mounted. A conditional entry declaring a signature is
         * [StubIndexInvalidException].
         */
        fun of(
            mounts: List<Mount>,
            precedence: Precedence = Precedence.DEFAULT,
        ): SetMerge {
            var vocabulary = Vocabulary.EMPTY
            val rows = ArrayList<PolicyRow>()
            val mounted = ArrayList<Mounted>()
            for (mount in mounts) {
                vocabulary = vocabulary.merge(mount.vocabulary)
                rows += mount.policy
                val rank = precedence.rank(mount.verification)
                mount.entries.mapTo(mounted) { (entry, extension) ->
                    Mounted(mount.position, rank, mount.provenance, entry, extension)
                }
            }
            val merge = SetMerge(vocabulary, TaintPolicy(rows), mounted)
            for ((subject, slots) in fold(mounted)) merge.add(subject, slots)
            merge.keyClassAliases()
            return merge
        }

        // Subjects and conditions keep the order of their first entry; entries are written weakest first so the last write wins.
        private fun fold(mounted: List<Mounted>): Map<ModelSubject, Slots> {
            val inForce = LinkedHashMap<ModelSubject, Slots>()
            for (item in mounted) {
                val entry = item.entry
                if (entry.condition != null && entry.signature != null) {
                    throw StubIndexInvalidException("Conditional entry for '${entry.subject}' declares a signature")
                }
                inForce.getOrPut(entry.subject) { Slots() }.getOrPut(entry.condition) { EnumMap(OverrideUnit::class.java) }
            }
            val weakestFirst = compareByDescending<Mounted> { it.rank }.thenBy { it.position }
            for (item in mounted.sortedWith(weakestFirst)) {
                val slots = inForce.getValue(item.entry.subject).getValue(item.entry.condition)
                for (unit in declaredUnits(item.entry)) slots[unit] = item
            }
            return inForce
        }

        // The unit whose entry FactLists reads the fact from.
        private fun unitOf(fact: Fact): OverrideUnit =
            when (fact) {
                is ReturnsFact, is FlowFact, is CharactersFact -> OverrideUnit.VALUE
                is SourceFact -> OverrideUnit.SOURCES
                is SinkFact -> OverrideUnit.SINKS
                is SanitizerFact -> OverrideUnit.SANITIZERS
                is ThrowsFact -> OverrideUnit.THROWS
            }

        private fun declaredUnits(entry: ModelEntry): List<OverrideUnit> =
            listOfNotNull(
                OverrideUnit.SIGNATURE.takeIf { entry.signature != null },
                OverrideUnit.VALUE.takeIf { entry.body.returns != null },
                OverrideUnit.SOURCES.takeIf { entry.body.sources != null },
                OverrideUnit.SINKS.takeIf { entry.body.sinks != null },
                OverrideUnit.SANITIZERS.takeIf { entry.body.sanitizers != null },
                OverrideUnit.THROWS.takeIf { entry.body.throws != null },
            )
    }
}
