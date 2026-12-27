package edu.jhu.cobra.externs.phpstubs

import edu.jhu.cobra.commons.phpmodels.ClassConstantSubject
import edu.jhu.cobra.commons.phpmodels.ClassSubject
import edu.jhu.cobra.commons.phpmodels.ConstantSubject
import edu.jhu.cobra.commons.phpmodels.FunctionSubject
import edu.jhu.cobra.commons.phpmodels.MethodSubject
import edu.jhu.cobra.commons.phpmodels.ModelSubject
import edu.jhu.cobra.commons.phpmodels.PropertySubject
import edu.jhu.cobra.commons.phpmodels.TaintPolicy
import edu.jhu.cobra.commons.phpmodels.VariableSubject
import edu.jhu.cobra.commons.phpmodels.Vocabulary

/**
 * The read surface of one merge of document sets: exact lookup per declaration kind, enumeration per
 * declaration kind and per fact kind, and the accumulated vocabulary and policy.
 *
 * Every exact lookup spells its subject in PHP's own grammar (`substr`, `mysqli::query`, `PDO::ATTR_ERRMODE`,
 * `mysqli::$insert_id`, `$_GET`); a name that is not a spelling of the kind is the format library's
 * [IllegalArgumentException], and an absent subject is null. Exact accessors do not interpret patterns.
 * Canonical function/class pattern queries use the immutable merge
 * dictionary and return only records with an effective signature, excluding class-alias keys.
 */
public interface BuiltinLookup {
    /** The record of the function spelled [name], or null. */
    public fun function(name: String): BuiltinRecord<FunctionSubject>?

    /** The record of the class spelled [name], whether its declared name or a class alias, or null. */
    public fun clazz(name: String): BuiltinRecord<ClassSubject>?

    /** The record of the method spelled `Owner::name`, or null. */
    public fun method(spelling: String): BuiltinRecord<MethodSubject>?

    /** The record of the method [name] of class [owner], or null. */
    public fun method(
        owner: String,
        name: String,
    ): BuiltinRecord<MethodSubject>?

    /** The record of the global constant spelled [name], case preserved, or null. */
    public fun constant(name: String): BuiltinRecord<ConstantSubject>?

    /** The record of the class constant spelled `Owner::NAME`, or null. */
    public fun classConstant(spelling: String): BuiltinRecord<ClassConstantSubject>?

    /** The record of the class constant [name] of class [owner], or null. */
    public fun classConstant(
        owner: String,
        name: String,
    ): BuiltinRecord<ClassConstantSubject>?

    /** The record of the property spelled `Owner::$name`, or null. */
    public fun property(spelling: String): BuiltinRecord<PropertySubject>?

    /** The record of the property [name] of class [owner], or null. */
    public fun property(
        owner: String,
        name: String,
    ): BuiltinRecord<PropertySubject>?

    /** The record of the predefined variable spelled `$name`, or null. */
    public fun variable(name: String): BuiltinRecord<VariableSubject>?

    /** The record of an already built declaration [subject], or null; a class alias spelling has no record. */
    public fun record(subject: ModelSubject): BuiltinRecord<ModelSubject>?

    /** All canonical declared functions accepted by [pattern], once each; existence consumes the first result. */
    public fun matchingFunctions(pattern: NamePattern): Sequence<BuiltinRecord<FunctionSubject>>

    /** All canonical declared classes accepted by [pattern], once each; alias keys are not declarations. */
    public fun matchingClasses(pattern: NamePattern): Sequence<BuiltinRecord<ClassSubject>>

    /** Every function record, in Mount Order of its subject's first mounted entry. */
    public val functions: Collection<BuiltinRecord<FunctionSubject>>

    /** Every class record once, in Mount Order of its subject's first mounted entry, whatever its class aliases. */
    public val classes: Collection<BuiltinRecord<ClassSubject>>

    /** Every method record, in Mount Order of its subject's first mounted entry. */
    public val methods: Collection<BuiltinRecord<MethodSubject>>

    /** Every global constant record, in Mount Order of its subject's first mounted entry. */
    public val constants: Collection<BuiltinRecord<ConstantSubject>>

    /** Every class constant record, in Mount Order of its subject's first mounted entry. */
    public val classConstants: Collection<BuiltinRecord<ClassConstantSubject>>

    /** Every property record, in Mount Order of its subject's first mounted entry. */
    public val properties: Collection<BuiltinRecord<PropertySubject>>

    /** Every predefined variable record, in Mount Order of its subject's first mounted entry. */
    public val variables: Collection<BuiltinRecord<VariableSubject>>

    /** Every sink fact over every record, in record order, then condition, unit and document order. */
    public val sinkFacts: List<SinkFact>

    /** Every source fact over every record, in record order, then condition, unit and document order. */
    public val sourceFacts: List<SourceFact>

    /** Every sanitizer fact over every record, in record order, then condition, unit and document order. */
    public val sanitizerFacts: List<SanitizerFact>

    /** Every flow fact over every record, in record order, then condition, unit and document order. */
    public val flows: List<FlowFact>

    /** Every characters fact over every record, in record order, then condition, unit and document order. */
    public val characters: List<CharactersFact>

    /** Every returns fact over every record, in record order, then condition, unit and document order. */
    public val returns: List<ReturnsFact>

    /** Every throws fact over every record, in record order, then condition, unit and document order. */
    public val throws: List<ThrowsFact>

    /**
     * The root of the document set whose entry in force states [fact]: a classpath root (`/taint-rules/`) or a
     * directory path, each ending in `/`. Null for a fact this lookup does not hold, and in an implementation that
     * knows no sets.
     */
    public fun rootOf(fact: Fact): String? = null

    /** The vocabulary accumulated over every mounted set. */
    public val vocabulary: Vocabulary

    /** The taint policy accumulated over every mounted set. */
    public val policy: TaintPolicy
}
