# Stubs API

> Typed lookup over the mounted Document Sets.

## Quick Start

```kotlin
import edu.jhu.cobra.externs.phpstubs.PhpStubs
import edu.jhu.cobra.externs.phpstubs.callableSignature

val record = PhpStubs.function("strlen")
println(record?.callableSignature?.returnType)
println(record?.sinkFacts)
```

## API

### Construction

- `PhpStubs` and its companion implement `BuiltinLookup`; the companion reads the bundled instance on first access.
- `with(vararg roots: String): PhpStubs` mounts classpath roots after this instance’s sets; the receiver is unchanged.
- `with(vararg dirs: Path): PhpStubs` mounts filesystem directories after this instance’s sets; the receiver is unchanged.
- `libraries: List<LibrarySet>` lists available Composer package metadata; each row has `package: String`, `version: String`, `upstreams: List<String>` and `root: String`.
- `withLibraries(vararg packages: String): PhpStubs` mounts selected generated Library Sets in the supplied order, each followed by the hand-maintained set of its package when one exists; unknown names raise `IllegalArgumentException`.
- `BundledSets.libraries: List<LibrarySet>` and `BundledSets.vocabulary: Vocabulary` equal the members of `PhpStubs` and load no bundled Model; use them to check a name before the first lookup.

### Exact and pattern queries

| Member | Return | Input |
|--------|--------|-------|
| `function(name: String)` | `BuiltinRecord<FunctionSubject>?` | PHP function spelling |
| `clazz(name: String)` | `BuiltinRecord<ClassSubject>?` | Class spelling or a declared class alias |
| `method(spelling: String)` | `BuiltinRecord<MethodSubject>?` | `Owner::name` |
| `method(owner: String, name: String)` | `BuiltinRecord<MethodSubject>?` | Owner and member separately |
| `constant(name: String)` | `BuiltinRecord<ConstantSubject>?` | Global constant spelling |
| `classConstant(spelling: String)` | `BuiltinRecord<ClassConstantSubject>?` | `Owner::NAME` |
| `classConstant(owner: String, name: String)` | `BuiltinRecord<ClassConstantSubject>?` | Owner and member separately |
| `property(spelling: String)` | `BuiltinRecord<PropertySubject>?` | `Owner::$name` |
| `property(owner: String, name: String)` | `BuiltinRecord<PropertySubject>?` | Pass the owner separately and the member name without `$` |
| `variable(name: String)` | `BuiltinRecord<VariableSubject>?` | `$name` |
| `record(subject: ModelSubject)` | `BuiltinRecord<ModelSubject>?` | Declaration/operation subject; class-alias keys are not consulted |
| `matchingFunctions(pattern: NamePattern)` | `Sequence<BuiltinRecord<FunctionSubject>>` | Canonical complete-name pattern |
| `matchingClasses(pattern: NamePattern)` | `Sequence<BuiltinRecord<ClassSubject>>` | Canonical complete-name pattern, excluding alias keys |

- Exact lookup returns null when absent and propagates the subject creator’s `IllegalArgumentException` on validation failure.
- `NamePattern(parts: List<NamePattern.Part>)` accepts `Part.Literal(text: String)` and `Part.Gap`; callers supply PHP ASCII-folded literal text. For PHP byte matching, supply one character per byte in each literal and in the name passed to `matches`, including for non-ASCII names. Each gap accepts any string, including empty, independently.
- `NamePattern.matches(canonicalName: String): Boolean` accepts only the complete spelling, with one optional leading root separator.

### Enumeration and records

- Each declaration collection lists canonical records once in order of first mount.
  - `functions: Collection<BuiltinRecord<FunctionSubject>>`
  - `classes: Collection<BuiltinRecord<ClassSubject>>`
  - `methods: Collection<BuiltinRecord<MethodSubject>>`
  - `constants: Collection<BuiltinRecord<ConstantSubject>>`
  - `classConstants: Collection<BuiltinRecord<ClassConstantSubject>>`
  - `properties: Collection<BuiltinRecord<PropertySubject>>`
  - `variables: Collection<BuiltinRecord<VariableSubject>>`
- `sinkFacts: List<SinkFact>`, `sourceFacts: List<SourceFact>`, `sanitizerFacts: List<SanitizerFact>`, `flows: List<FlowFact>`, `characters: List<CharactersFact>`, `returns: List<ReturnsFact>`, `throws: List<ThrowsFact>` enumerate Facts in record, Condition, unit and document order.
- `rootOf(fact: Fact): String?` names the root of the Document Set that states an enumerated Fact, or null for a Fact the lookup does not hold.
- `vocabulary: Vocabulary` and `policy: TaintPolicy` expose the accumulated names and policy.
- `BuiltinRecord<S : ModelSubject>` holds `subject: S`, `extension: String?`, `signature: SignatureInfo?`, and the seven Fact lists; `facts: List<Fact>` concatenates returns, flows, characters, sources, sinks, sanitizers and throws in that order.
- `extension` is derived from the mount supplying the effective Signature, or null when that mount does not derive extension metadata.
- These extension properties return null when the record has no Signature.
  - `BuiltinRecord<FunctionSubject>.callableSignature: CallableSignature?`
  - `BuiltinRecord<MethodSubject>.callableSignature: CallableSignature?`
  - `BuiltinRecord<ClassSubject>.classSignature: ClassSignature?`
  - `BuiltinRecord<ConstantSubject>.typedSignature: TypedSignature?`
  - `BuiltinRecord<ClassConstantSubject>.typedSignature: TypedSignature?`
  - `BuiltinRecord<PropertySubject>.propertySignature: PropertySignature?`
- `BuiltinRecord` construction requires a Signature or at least one Fact and requires each Fact’s `owner` to equal `subject`; violations raise `IllegalArgumentException`.

### Fact fields

- Each Fact has `owner: ModelSubject` and `condition: ArgPattern?`. A null `condition` is unconditional. Match a non-null Condition with `matches(actual: List<IPrimitiveVal?>): Boolean?`; a null matching result is undecidable and the caller chooses its applicable rule.

| Type | Additional fields |
|------|-------------------|
| `SinkFact` | `port: Port.Sink`, `vulnType: VulnTypeId` |
| `SourceFact` | `sourceKinds: Set<SourceKindId>`, `at: Port.Argument?`, `keys: List<KeyPattern>?` |
| `SanitizerFact` | `vulnTypes: Set<VulnTypeId>`, `check: ArgumentCheck?`, `contexts: Set<OutputContext>? = null`. For a result, a set limits neutralization to its members and null names no Output context. |
| `FlowFact` | `from: Port.Input`, `to: Port`, `unchanged: Boolean` (true: the call returns the value at `from` itself) |
| `CharactersFact` | `bound: CharacterBound` |
| `ReturnsFact` | `kind: ReturnKind`, `callbacks: List<CallbackInvocation>`, `effects: List<Nothing>?` (the empty list only when the winning entry states `effects: []` and its set's `provenance.yaml` states `manual`) |
| `ThrowsFact` | `classes: Set<ClassSubject>` |

- `VulnType` enumerates `sqli`, `cmdi`, `codei`, `xss`, `headeri`, `ssrf`, `pathtrav`, `fileinc`, `deser`, `callablei`, `ldapi`, `xpathi`, `schemei`, `openredirect`, `nosqli`, `templatei`; `id: VulnTypeId` is its typed name.
- `SourceKind` enumerates `user-input`, `external-input` and `server-path`; `id: SourceKindId` is its typed name.
- A consumer-added name can be compared by its typed identifier without a library enum constant.

### Resource API and errors

- `StubResources.MODELS`, `VALUE_RULES`, `VOCABULARY`, `TAINT`, `TAINT_RULES` and `PSALM_MAPPING` name the bundled resources.
- `StubResources.opener(root: String): ResourceOpener` opens a relative path under the classpath root and returns null for an absent resource.
- `StubIndexNotFoundException` reports a missing manifest, listed document, catalog or mapping resource.
- `StubIndexInvalidException` reports a malformed set/catalog, missing required provenance, generated-set violation, conditional Signature or colliding class-alias key; the cause retains format failure details.

## Configuration

- Supply consumer roots holding `index.txt`; the listed documents follow the dependency-owned Document Set format. Without provenance a consumer set mounts as manual.
- Select exact names from `PhpStubs.libraries`; selection does not infer an installed version from `composer.lock`.
- Use `PhpStubs.withLibraries("laravel/framework")` for bundled package data and apply later manual corrections with the returned lookup’s `with` methods.

## Gotchas

- Functions, classes and methods fold ASCII case. Global constants retain case except root `TRUE`, `FALSE`, `NULL`, whose case variants identify the same Matching Subject.
- Declaration existence is `signature != null`; a Fact-only record does not prove a declaration exists.
- Read `PHP_INT_MAX`, `PHP_INT_MIN` and `PHP_INT_SIZE` as 64-bit PHP constants. A null `typedSignature.value`, as for `PHP_OS` or `PHP_VERSION_ID`, leaves the value unknown.
- `filter_var` has conditional sanitizer Facts for five filters and no unconditional sanitizer Fact.
- For each Matching Subject and Condition, read the winning Value unit from its `ReturnsFact` (return classification, callbacks and effects), flows and character bound. Missing fields stay absent.
- An empty `ThrowsFact.classes` asserts no throws within the format boundary; an absent ThrowsFact asserts nothing. The [indirect-call extraction gap](../design-extraction.md#open-gaps) remains uncorrected.
