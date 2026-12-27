# PHP Stubs — Lookup Design

Software structure of `BuiltinLookup`: the merge over the bundled sets,
the record and fact types a consumer reads, and the `PhpStubs` facade.
Domain semantics: [model-lookup.md](model-lookup.md). Mount and merge
types: [design-merge.md](design-merge.md). Fold algorithm:
[spec-merge.md](spec-merge.md). Resource roots and set layouts:
[design.md](design.md).

## Design Overview

- **Classes:** `PhpStubs` (final class; companion delegates to the bundled
  instance), `BundledSets` (object), `BuiltinRecord<S>` (data class), `SinkFact`, `SourceFact`,
  `SanitizerFact`, `FlowFact`, `CharactersFact`, `ReturnsFact`, `ThrowsFact` (data classes),
  `VulnType` and `SourceKind` (enums); `SetMerge`, `Mount`, `MountSequence` (internal,
  [design-merge.md](design-merge.md))
- **Abstract:** `BuiltinLookup` (interface: every read of one merge),
  `Fact` (sealed interface)
- **External types (commons-phpmodels):** `DocumentSetLoader`,
  `DocumentSet`, `ResourceOpener`, `VocabularyMappingLoader`,
  `VocabularyMapping`, `ModelEntry`, `ModelSubject` and its eight subtypes,
  `ArgPattern`, `SignatureInfo` and its four subtypes, `SinkDecl`,
  `SourceDecl`, `SanitizerDecl`, `ArgumentCheck`, `Propagation`, `CharacterClass`,
  `ReturnKind`, `Vocabulary`, `TaintPolicy`, `VulnTypeId`, `SourceKindId`, `Precedence`, `Verification`
- **Relationships:** `PhpStubs` holds one `SetMerge`; `SetMerge` folds `Mount`s
  (one per set, in mount order) into records; a `BuiltinRecord` owns its
  `Fact`s; every `Fact` carries its owner Matching Subject and its condition. The
  companion holds the bundled `PhpStubs`; `with` builds a second one from
  the bundled mounts plus consumer set mounts. All arrows one-way into the
  format library.
- **Exceptions:** [design.md](design.md) Exception / Error Types.
- **Dependency roles:** Facade: `PhpStubs`. Contract: `BuiltinLookup`.
  Aggregate: `SetMerge`. Data holders: `BuiltinRecord`, the facts.
  Decoder and validator: commons-phpmodels.

Package `edu.jhu.cobra.externs.phpstubs`, `explicitApi()`. commons-phpmodels
stays an `api` dependency; commons-value is reached through it (`ArgPattern`
holds `IPrimitiveVal`) and is not declared directly; SnakeYAML is a direct implementation dependency for the library catalog.

## Class / Type Specifications

### BuiltinLookup (interface)

**Responsibility:** The read surface of one merge: exact lookup per
declaration kind, enumeration per declaration kind and per fact kind, the
accumulated vocabulary and policy. Implemented by `PhpStubs` and, by
delegation, by its companion, so `PhpStubs.function("substr")` and
`PhpStubs.with(dir).function("substr")` are the same call on two merges.

**Members** (reads of a built merge; the seven fact lists are built on first read):

| Member | Return | Behavior |
|--------|--------|----------|
| `function(name)` | `BuiltinRecord<FunctionSubject>?` | `FunctionSubject.parse(name)`, map read |
| `clazz(name)` | `BuiltinRecord<ClassSubject>?` | `ClassSubject.parse(name)`, map read; a class-alias key reads its record ([relations](model-lookup.md#relations)) |
| `method(spelling)` / `method(owner, name)` | `BuiltinRecord<MethodSubject>?` | `MethodSubject.parse` / constructor, map read |
| `constant(name)` | `BuiltinRecord<ConstantSubject>?` | `ConstantSubject.parse(name)`, map read |
| `classConstant(spelling)` / `classConstant(owner, name)` | `BuiltinRecord<ClassConstantSubject>?` | parse / constructor, map read |
| `property(spelling)` / `property(owner, name)` | `BuiltinRecord<PropertySubject>?` | parse / constructor, map read |
| `variable(name)` | `BuiltinRecord<VariableSubject>?` | `VariableSubject.parse(name)`, map read |
| `record(subject)` | `BuiltinRecord<ModelSubject>?` | reads the subject map, including the invocation operation; an alias key inserted only into the class map is not consulted |
| `functions`, `classes`, `methods`, `constants`, `classConstants`, `properties`, `variables` | `Collection<BuiltinRecord<…>>` | every record of the kind once, in the [enumeration order](model-lookup.md#invariants) |
| `sinkFacts`, `sourceFacts`, `sanitizerFacts`, `flows`, `characters`, `returns`, `throws` | `List<…Fact>` | every Fact of the kind in [enumeration order](model-lookup.md#invariants) |
| `rootOf(fact)` | `String?` | the root of the set whose entry in force states the Fact: a classpath root (`/taint-rules/`) or a directory path, each ending in `/`; `null` for a Fact this lookup does not hold, and by default in another implementation |
| `vocabulary` | `Vocabulary` | accumulated over every mounted set |
| `policy` | `TaintPolicy` | accumulated over every mounted set |
| `matchingFunctions(pattern)`, `matchingClasses(pattern)` | `Sequence<BuiltinRecord<…>>` | every canonical record with an effective Signature through the [name query](#namepattern-and-canonical-matches) |

A name that is not a PHP spelling of the kind is the format library's
`IllegalArgumentException`; an absent subject is `null`. Pattern matching of canonical function/class declarations uses the query below; exact accessors do not interpret patterns.

### PhpStubs (final class)

**Responsibility:** One `BuiltinLookup` over one `SetMerge`, plus the
construction of merges. The bundled merge is built once when the class
initializes and shared; every extension merge is a new instance.

**Constructor (internal):** `PhpStubs(mounts: List<Mount>)`; the instance
holds its mounts (so `with` can extend them) and `SetMerge.of(mounts)`.

**Companion:** `companion object : BuiltinLookup by bundled`, where
`bundled` is a top-level private `PhpStubs` over the mounts a
`MountSequence` builds in [design.md](design.md) mount order (the psalm
mapping read once from `StubResources.PSALM_MAPPING`). The constructor is
internal, not private, because a top-level value cannot call a private
constructor, and the companion cannot be referenced during its own
initialization ([impl.md](impl.md)). The companion declares `with`
overloads forwarding to `bundled`, since delegation covers interface
members only.

**Methods:**
- `fun with(vararg roots: String): PhpStubs` — classpath roots, each
  opened through `StubResources.opener`, mounted after this instance's
  mounts in the given order.
- `fun with(vararg dirs: Path): PhpStubs` — filesystem directories,
  opened relative to each directory, mounted the same way.
- **Behavior:** every consumer set decodes through
  `DocumentSetLoader.load(opener, vocabulary, mapping = null)` against the
  vocabulary accumulated so far; a set without `provenance.yaml` mounts as
  `Verification.MANUAL` for rank and states no provenance, so its Value
  units project no effects assertion (`ReturnsFact` below). The receiver
  is unchanged.
- **Errors:** `StubIndexNotFoundException` (absent manifest or document),
  `StubIndexInvalidException` (any other set-load failure, cause attached).

### BundledSets (object)

**Responsibility:** The names the shipped sets declare, for a caller that checks a name before it needs any Model. The first access to `PhpStubs` loads every bundled set; an access to this object loads none that has Models. Each member is read once, on first access.

- `libraries: List<LibrarySet>` — the [catalog](design-taint-libraries.md#libraryset) of the selectable Library Sets. `PhpStubs.libraries` is this list.
- `vocabulary: Vocabulary` — equal to `PhpStubs.vocabulary`. Of the bundled sets only `StubResources.VOCABULARY` declares names, and it lists no document.

### BuiltinRecord<S : ModelSubject> (data class)

**Responsibility:** Groups the effective Signature, its PHP extension when known, and all Facts in force across Conditions for one Matching Subject.

**State/Fields:** `subject: S`, `extension: String?`,
`signature: SignatureInfo?`, `returns: List<ReturnsFact>`,
`flows: List<FlowFact>`, `characters: List<CharactersFact>`,
`sourceFacts: List<SourceFact>`, `sinkFacts: List<SinkFact>`,
`sanitizerFacts: List<SanitizerFact>`, `throws: List<ThrowsFact>`.

**Validation (`init`):** every fact's `owner == subject`; at least one of
`signature` or a fact present.

### Fact (sealed interface) and its seven data classes

**Responsibility:** Expose the [Fact](glossary/glossary-lookup.md#fact) through typed fields. A consumer matches
`condition` against its own call arguments through `ArgPattern.matches` and
applies its own rule to an undecidable outcome; the library ranks nothing.

**Common fields:** `owner: ModelSubject`, `condition: ArgPattern?` (`null`
for an unconditional entry).

| Type | Own fields | From |
|------|------------|------|
| `SinkFact` | `port: Port.Sink`, `vulnType: VulnTypeId` | one `SinkDecl` |
| `SourceFact` | `sourceKinds: Set<SourceKindId>`, `at: Port.Argument?`, `keys: List<KeyPattern>?` | one `SourceDecl` |
| `SanitizerFact` | `vulnTypes: Set<VulnTypeId>`, `check: ArgumentCheck?`, `contexts: Set<OutputContext>? = null` | one `SanitizerDecl` |
| `FlowFact` | `from: Port.Input`, `to: Port`, `unchanged: Boolean` | one `Propagation` |
| `CharactersFact` | `bound: CharacterBound` | the `characters` section, whole: the bytes the result may hold; the bound keeps its at-least-one-field invariant |
| `ReturnsFact` | `kind: ReturnKind`, `callbacks: List<CallbackInvocation>`, `effects: List<Nothing>?` | the return classification, invocation declarations and effects assertion of the winning value unit; `effects` is the empty list only when that unit's entry states `effects: []` and its set's `provenance.yaml` states Verification `manual`, and null otherwise, including for a set without `provenance.yaml` |
| `ThrowsFact` | `classes: Set<ClassSubject>` | the `throws` section, whole: the empty set states the subject throws none |

### VulnType, SourceKind (enums)

**Responsibility:** Compile-time names for the Canonical Vocabulary so a
consumer filters without spelling a string: `VulnType.SQLI.id` is
`VulnTypeId("sqli")`; `SourceKind.USER_INPUT.id` is `SourceKindId("user-input")`.
Sixteen and three constants, each holding its `id`. A repository test asserts
the bundled vocabulary document declares exactly these names; a vulnerability
type a consumer set adds has no enum constant and is compared by `VulnTypeId`.

### NamePattern and canonical matches

`NamePattern` is public immutable graph-free input, a sequence of typed `Literal` and `Gap` parts. A gap accepts any string at that occurrence. Its dedicated NFA transition operation serves both `matches(canonicalName)` and trie queries; a name boundary is accepted only when the complete pattern is accepted. The matcher compares characters. The consumer supplies PHP ASCII-folded literal segments; a consumer that matches PHP bytes supplies one character per byte in each literal and in each name it passes to `matches`. A trie key holds one character per PHP byte of the record name's canonical text (`StrVal(name).toByteArray()`), so a consumer that matches PHP bytes reaches a name that is not ASCII, such as a mounted `é_run`; the key of an ASCII name is the name itself, and every bundled name is ASCII (`BuiltinNameAsciiTest`). One optional leading root separator is accepted without duplicating canonical outputs. Source/provenance remains with the consumer, never in the dictionary.

`BuiltinLookup.matchingFunctions(pattern)` and `matchingClasses(pattern)` return lazy sequences of existing canonical records with effective signatures. `SetMerge` owns ordinary tries populated during final record construction, before alias-key expansion. A query cursor keeps DFS frames and NFA states, emits each terminal once and retains no global query memo. First-item existence and full enumeration share that cursor; neither caps output at a consumer candidate bound. Exact lookup and enumeration retain their own contracts and ordering.

Resource bounds: [Canonical Name Query](spec-merge.md#canonical-name-query).

## Function Specifications

Typed signature accessors: top-level extension properties, one per
declaration kind, narrowing `BuiltinRecord.signature` and `null` when absent:
`BuiltinRecord<FunctionSubject>.callableSignature`,
`BuiltinRecord<MethodSubject>.callableSignature`,
`BuiltinRecord<ClassSubject>.classSignature`,
`BuiltinRecord<ConstantSubject>.typedSignature`,
`BuiltinRecord<ClassConstantSubject>.typedSignature`,
`BuiltinRecord<PropertySubject>.propertySignature`. The format library
already rejects a signature subtype that does not match the subject kind.

## Validation Rules

- Existence of a declaration is `signature != null`; a record with facts
  and no signature (a taint-only function, every predefined variable) is a
  record all the same, so no fact is dropped by the merge.
- A vulnerability type or source kind a fact carries is declared in `vocabulary`; the
  format library verified it when the set decoded.
- Each declaration subject appears in one kind map. `functions.size` counts distinct function subjects across mounts and `classes.size` counts class declarations once regardless of [alias keys](design-merge.md#setmerge-internal-class). The `dynamic_invocation` operation appears only in `SetMerge.records`.
- Two `PhpStubs` built from equal mount lists hold equal records.
- No public type of this file holds a psalm name or a precedence, and only
  `rootOf` names a set root: records and Facts stay equal across lookups.

## Exception / Error Types

Lookup and construction errors are specified by [the resource design](design.md#exception--error-types).

## Caller Examples

```kotlin
import edu.jhu.cobra.externs.phpstubs.PhpStubs
import edu.jhu.cobra.externs.phpstubs.callableSignature

val record = PhpStubs.function("strlen")
println(record?.callableSignature)
println(record?.flows)
```
