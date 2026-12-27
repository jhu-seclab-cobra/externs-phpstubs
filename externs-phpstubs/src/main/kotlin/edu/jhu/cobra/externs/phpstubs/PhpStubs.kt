package edu.jhu.cobra.externs.phpstubs

import edu.jhu.cobra.commons.phpmodels.ClassConstantSubject
import edu.jhu.cobra.commons.phpmodels.ClassSubject
import edu.jhu.cobra.commons.phpmodels.ConstantSubject
import edu.jhu.cobra.commons.phpmodels.DocumentSetLoader
import edu.jhu.cobra.commons.phpmodels.FunctionSubject
import edu.jhu.cobra.commons.phpmodels.MethodSubject
import edu.jhu.cobra.commons.phpmodels.ModelSubject
import edu.jhu.cobra.commons.phpmodels.PropertySubject
import edu.jhu.cobra.commons.phpmodels.ResourceOpener
import edu.jhu.cobra.commons.phpmodels.TaintPolicy
import edu.jhu.cobra.commons.phpmodels.VariableSubject
import edu.jhu.cobra.commons.phpmodels.Vocabulary
import edu.jhu.cobra.commons.phpmodels.VocabularyMappingLoader
import java.nio.file.Files
import java.nio.file.Path

// Parent of the hand-maintained sets of library packages, one directory for each, named as the generated root.
private const val LIBRARY_RULES = "/library-rules/"

// The bundled merge: built on the first access to PhpStubs and shared by every later lookup.
private val bundled: PhpStubs = PhpStubs(bundledMounts())

// Mount order: generated set, value rules, canonical vocabulary, taint (mapped), taint rules (mapped).
private fun bundledMounts(): List<Mount> {
    val mapping =
        StubResources::class.java.getResourceAsStream(StubResources.PSALM_MAPPING)?.use(VocabularyMappingLoader::load)
            ?: throw StubIndexNotFoundException(StubResources.PSALM_MAPPING)
    return MountSequence()
        .mount(StubResources.MODELS, StubResources.opener(StubResources.MODELS), fallback = null, generated = true)
        .mount(StubResources.VALUE_RULES, StubResources.opener(StubResources.VALUE_RULES), fallback = null)
        .mount(StubResources.VOCABULARY, StubResources.opener(StubResources.VOCABULARY), fallback = null)
        .mount(StubResources.TAINT, StubResources.opener(StubResources.TAINT), mapping, fallback = null)
        .mount(StubResources.TAINT_RULES, StubResources.opener(StubResources.TAINT_RULES), mapping, fallback = null)
        .toList()
}

/**
 * The names that the shipped sets declare. A caller checks a name here before it needs any Model: a first access to
 * [PhpStubs] loads every bundled set, and this object loads none that has Models.
 */
public object BundledSets {
    /** Selectable generated library sets, decoded from the shipped catalog. */
    public val libraries: List<LibrarySet> by lazy { libraryCatalog() }

    /** The vocabulary of the bundled lookup. One bundled set declares all of it and has no Models. */
    public val vocabulary: Vocabulary by lazy {
        DocumentSetLoader.load(StubResources.opener(StubResources.VOCABULARY)).vocabulary
    }
}

/**
 * One [BuiltinLookup] over one merge of document sets. The companion is the lookup over the bundled sets,
 * so `PhpStubs.function("substr")` reads the bundled merge; [with] and [plus] build a second lookup that
 * mounts consumer sets after the bundled ones, leaving the receiver unchanged.
 *
 * Every bundled-set error surfaces on the first access to this class; an extension-set error surfaces
 * from the call that mounts it.
 */
public class PhpStubs internal constructor(
    private val mounts: List<Mount>,
) : BuiltinLookup {
    private val merge = SetMerge.of(mounts)

    override fun function(name: String): BuiltinRecord<FunctionSubject>? = merge.functions[FunctionSubject.parse(name)]

    override fun clazz(name: String): BuiltinRecord<ClassSubject>? = merge.classes[ClassSubject.parse(name)]

    override fun method(spelling: String): BuiltinRecord<MethodSubject>? = merge.methods[MethodSubject.parse(spelling)]

    override fun method(
        owner: String,
        name: String,
    ): BuiltinRecord<MethodSubject>? = merge.methods[MethodSubject(ClassSubject.parse(owner).name, name)]

    override fun constant(name: String): BuiltinRecord<ConstantSubject>? = merge.constants[ConstantSubject.parse(name)]

    override fun classConstant(spelling: String): BuiltinRecord<ClassConstantSubject>? =
        merge.classConstants[ClassConstantSubject.parse(spelling)]

    override fun classConstant(
        owner: String,
        name: String,
    ): BuiltinRecord<ClassConstantSubject>? = merge.classConstants[ClassConstantSubject(ClassSubject.parse(owner).name, name)]

    override fun property(spelling: String): BuiltinRecord<PropertySubject>? = merge.properties[PropertySubject.parse(spelling)]

    override fun property(
        owner: String,
        name: String,
    ): BuiltinRecord<PropertySubject>? = merge.properties[PropertySubject(ClassSubject.parse(owner).name, name)]

    override fun variable(name: String): BuiltinRecord<VariableSubject>? = merge.variables[VariableSubject.parse(name)]

    override fun record(subject: ModelSubject): BuiltinRecord<ModelSubject>? = merge.records[subject]

    override fun matchingFunctions(pattern: NamePattern): Sequence<BuiltinRecord<FunctionSubject>> =
        Sequence { merge.functionNames.matches(pattern) }

    override fun matchingClasses(pattern: NamePattern): Sequence<BuiltinRecord<ClassSubject>> =
        Sequence { merge.classNames.matches(pattern) }

    override val functions: Collection<BuiltinRecord<FunctionSubject>> get() = merge.functions.values

    override val classes: Collection<BuiltinRecord<ClassSubject>> get() = DeclaredClasses(merge.classes)

    override val methods: Collection<BuiltinRecord<MethodSubject>> get() = merge.methods.values

    override val constants: Collection<BuiltinRecord<ConstantSubject>> get() = merge.constants.values

    override val classConstants: Collection<BuiltinRecord<ClassConstantSubject>> get() = merge.classConstants.values

    override val properties: Collection<BuiltinRecord<PropertySubject>> get() = merge.properties.values

    override val variables: Collection<BuiltinRecord<VariableSubject>> get() = merge.variables.values

    override val sinkFacts: List<SinkFact> get() = merge.sinkFacts

    override val sourceFacts: List<SourceFact> get() = merge.sourceFacts

    override val sanitizerFacts: List<SanitizerFact> get() = merge.sanitizerFacts

    override val flows: List<FlowFact> get() = merge.flows

    override val characters: List<CharactersFact> get() = merge.characters

    override val returns: List<ReturnsFact> get() = merge.returns
    override val throws: List<ThrowsFact> get() = merge.throws

    override fun rootOf(fact: Fact): String? = merge.positionOf(fact)?.let { mounts[it].root }

    override val vocabulary: Vocabulary get() = merge.vocabulary

    override val policy: TaintPolicy get() = merge.policy

    /**
     * A lookup that mounts the consumer sets under the classpath [roots], in order, after this lookup's sets.
     *
     * @param roots Classpath directories each holding a manifest; a set without `provenance.yaml` mounts as manual.
     * @throws StubIndexNotFoundException If a manifest or a listed document is absent.
     * @throws StubIndexInvalidException If a set fails to load otherwise.
     */
    public fun with(vararg roots: String): PhpStubs = extend(roots.map { StubResources.normalize(it) to StubResources.opener(it) })

    /**
     * A lookup that mounts the consumer sets under the filesystem [dirs], in order, after this lookup's sets.
     *
     * @param dirs Directories each holding a manifest; a set without `provenance.yaml` mounts as manual.
     * @throws StubIndexNotFoundException If a manifest or a listed document is absent.
     * @throws StubIndexInvalidException If a set fails to load otherwise.
     */
    public fun with(vararg dirs: Path): PhpStubs = extend(dirs.map { "$it/" to directoryOpener(it) })

    /**
     * Mounts the generated sets for [packages] in the given order after this lookup's sets. The hand-maintained
     * set of a package, when one exists, is mounted directly after its generated set.
     *
     * @throws IllegalArgumentException If a package is absent from [libraries].
     * @throws StubIndexInvalidException If a selected set is malformed.
     */
    public fun withLibraries(vararg packages: String): PhpStubs {
        val roots =
            packages.map { name ->
                requireNotNull(libraries.singleOrNull { it.`package` == name }) { "Unknown library package: $name" }.root
            }
        val sets = roots.flatMap { listOfNotNull(it, handMaintainedRoot(it)) }
        return extend(sets.map { it to StubResources.opener(it) }, roots.toSet())
    }

    // The root of the hand-maintained set beside [generatedRoot], or null when the package has none.
    private fun handMaintainedRoot(generatedRoot: String): String? {
        val root = "$LIBRARY_RULES${generatedRoot.trimEnd('/').substringAfterLast('/')}/"
        return root.takeIf { StubResources::class.java.getResource("${it}provenance.yaml") != null }
    }

    private fun extend(
        sets: List<Pair<String, ResourceOpener>>,
        generatedRoots: Set<String> = emptySet(),
    ): PhpStubs {
        val sequence = MountSequence(mounts)
        for ((root, open) in sets) sequence.mount(root, open, generated = root in generatedRoots)
        return PhpStubs(sequence.toList())
    }

    private fun directoryOpener(dir: Path): ResourceOpener =
        ResourceOpener { path ->
            val file = dir.resolve(path)
            if (Files.isRegularFile(file)) Files.newInputStream(file) else null
        }

    /** The lookup over the bundled sets; [with] extends it. */
    public companion object : BuiltinLookup by bundled {
        /** [BundledSets.libraries]. */
        public val libraries: List<LibrarySet> get() = BundledSets.libraries

        /** [PhpStubs.withLibraries] over the bundled lookup. */
        public fun withLibraries(vararg packages: String): PhpStubs = bundled.withLibraries(*packages)

        /** [PhpStubs.with] over the bundled lookup. */
        public fun with(vararg roots: String): PhpStubs = bundled.with(*roots)

        /** [PhpStubs.with] over the bundled lookup. */
        public fun with(vararg dirs: Path): PhpStubs = bundled.with(*dirs)
    }
}
