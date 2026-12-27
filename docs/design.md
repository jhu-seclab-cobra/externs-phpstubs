# PHP Stubs — Design

The data side of the library: the resource roots, the five bundled sets and
their fixed mount order, the generated-set rules, and the
error types. The lookup surface — merge, records, facts, `PhpStubs` — is in
[design-lookup.md](design-lookup.md). Concepts: [concept.md](concept.md),
[concept-lookup.md](concept-lookup.md). Domain semantics:
[model-lookup.md](model-lookup.md). Fold: [spec-merge.md](spec-merge.md).

## Design Overview

- **Classes:** `StubResources` (object), `PhpStubs`, `BuiltinRecord<S>`,
  the seven fact types, `SetMerge`, `Mount` ([design-lookup.md](design-lookup.md));
  the php-src producers ([design-extraction.md](design-extraction.md))
- **External types (commons-phpmodels):** `DocumentSetLoader`,
  `DocumentSet`, `Document`, `ResourceOpener`, `VocabularyMappingLoader`,
  `VocabularyMapping`, `ModelEntry`, `ModelSubject` and its eight subtypes,
  `ArgPattern`, `SignatureInfo` and its four subtypes, `Vocabulary`,
  `TaintPolicy`, `Precedence`, `Verification`
- **Relationships:** `StubResources` names the roots and opens them;
  `PhpStubs` mounts the bundled roots in mount order through
  `DocumentSetLoader` (the psalm mapping decoded once by
  `VocabularyMappingLoader` and applied to the two psalm-named sets) and
  folds them in `SetMerge`. One-way: facade → `SetMerge` → format library.
- **Exceptions:** `StubIndexNotFoundException`, `StubIndexInvalidException`
  (both extend `RuntimeException`).
- **Dependency roles:** Resource roots and opener: `StubResources`.
  Facade and composition root: `PhpStubs`. Decoder and validator:
  commons-phpmodels.

Package `edu.jhu.cobra.externs.phpstubs`, one module, `explicitApi()`.
commons-phpmodels is an `api` dependency: its subject, signature, section,
and condition types are the record surface. SnakeYAML is a direct implementation dependency for the library catalog; commons-phpmodels owns Model decoding.

## Class / Type Specifications

### StubResources (object)

**Responsibility:** The classpath roots of every bundled set and the
opener over a root. Value tier: constants, because the layout is fixed by
this repository's build.

**Constants:** `MODELS = "/models/"`, `VALUE_RULES = "/value-rules/"`,
`VOCABULARY = "/vocabulary/"`, `TAINT = "/taint/"`,
`TAINT_RULES = "/taint-rules/"`, `PSALM_MAPPING = "/vocabulary/psalm-mapping.yaml"`.

**Methods:**
- `opener(root: String): ResourceOpener` — resolves a relative document
  path against `root` (trailing slash optional) through
  `Class.getResourceAsStream`; returns `null` for an absent resource.
  `MountSequence` records absences to raise `StubIndexNotFoundException`.

### mount order (private `bundledMounts()` of `PhpStubs.kt`)

The bundled mounts, in this order, each with its mapping:

| Position | Root | Mapping | Verification |
|----------|------|---------|--------------|
| 0 | `MODELS` | none | from `models/provenance.yaml` (generated) |
| 1 | `VALUE_RULES` | none | from its provenance (manual) |
| 2 | `VOCABULARY` | none | from its provenance (manual); empty manifest |
| 3 | `TAINT` | `PSALM_MAPPING` | from its provenance (generated) |
| 4 | `TAINT_RULES` | `PSALM_MAPPING` | from its provenance (manual) |

Each root decodes against the accumulated Vocabulary. An unmapped root contributes its declared Vocabulary and Policy rows.
A mapped root uses the Vocabulary Mapping for source names and contributes translated Policy rows without adding local names.
The five bundled roots require Set Provenance. Extensions use the [mount fallback](design-merge.md#mountsequence-internal-class) when provenance is absent.

**Generated-set rules** (position 0; each violation is a
`StubIndexInvalidException` naming the document and subject):
- No entry has a `VariableSubject`; predefined variables are not stubs.
- Every entry declares a `signature` and no condition.
- No two documents declare the same subject; the message names both.

Constant names retain case except the root keyword constants `TRUE`, `FALSE`, and `NULL`, whose ASCII case variants identify one Matching Subject; [the dependency owns this identity rule](https://github.com/jhu-seclab-cobra/commons-phpmodels/blob/d356ff45becb5983fc66ac544a00df6618ac224b/docs/model-declarations.md#subject-kinds).
The extension of each generated entry is data tier: derived from the
document's placement, never a constant in code.

The other four sets follow their own set rules
([design-taint.md](design-taint.md), [design-taint-rules.md](design-taint-rules.md),
[design-value-rules.md](design-value-rules.md)) and the format library's
duplicate rule per (subject, condition) within one document.

## Resource Layout

```
models/
├── index.txt              # build-generated manifest, sorted relative paths
├── provenance.yaml        # producers tools/convert_stubs.py v2, then the four php-src tools; verification generated
├── core.yaml              # extension "core"
├── language/              # hand-declared language constructs
│   ├── keyword.yaml       # 11 keyword functions + class exit, extension "keyword"
│   ├── scalar.yaml        # classes int, float, string, bool, array, extension "scalar"
│   └── legacy.yaml        # class resource, extension "legacy"
├── manual/<extension>.yaml       # hand-declared builtins for mysql, standard, and core
├── standard/standard_1..8.yaml   # extension "standard" (split suffix removed)
├── <category>/<extension>.yaml   # crypto, database, file, image, misc, network, system, text, xml
└── <extension>.yaml              # extensions only php-src declares (placement, design-extraction.md)
vocabulary/
├── index.txt              # comment only: the set ships no model document
├── provenance.yaml        # producer externs-phpstubs canonical vocabulary; verification manual
├── vocabulary.yaml        # sixteen vulnerability types (schemei and xss with a tokenizer language), three source kinds
├── policy.yaml            # user-input and external-input enable every type; server-path all but schemei
└── psalm-mapping.yaml     # psalm kinds → canonical names; has_quotes, cookie, user_secret, system_secret → ignore
```

The bundled declarations target 64-bit PHP. In `manual/core.yaml`,
`PHP_INT_SIZE` is 8 bytes, `PHP_INT_MAX` is 9223372036854775807 and
`PHP_INT_MIN` is -9223372036854775808. The integer value of
`FILTER_UNSAFE_RAW` is 516, the same as `FILTER_DEFAULT` in `core.yaml`,
and that of `FILTER_VALIDATE_BOOL` is 258, the same as
`FILTER_VALIDATE_BOOLEAN` there. `FILTER_NULL_ON_FAILURE` is 134217728.

For constants that vary with the host, PHP version, build or run,
`manual/core.yaml` supplies the type and omits the value. These include
`PHP_OS`, `PHP_EOL`, `PHP_VERSION_ID`, the `GLOB_*` flags and the standard
streams. An absent `typedSignature.value` denotes an unknown value of the
declared type.

The generated `core.yaml` supplies the floating-point limits, precision,
mathematical constants and error masks. Each constant belongs to one
document. If regeneration duplicates a manual declaration, loading fails
with both document names. `ManualDeclarationsTest` checks for overlap
without loading the set.

Generated documents carry the producer header of commons-phpmodels'
generated layer and are never hand-edited; language, manual, and
vocabulary documents are hand-maintained without one. A keyword function
declares one optional variadic `mixed` parameter and a `mixed` return; a
language class declares `classifier: class`. A manual entry declares its
PHP-manual signature and, where the manual states a flow, a propagation;
the reason is a comment.

The Gradle resource task writes `index.txt` for `models/`, `taint/`,
`taint-rules/`, `value-rules/` (main) and `models-test/` (test), listing
every document except `vocabulary.yaml`, `policy.yaml`, `provenance.yaml`,
and `psalm-mapping.yaml`; `vocabulary/index.txt` and every other test
fixture directory ship their own manifest. Set layouts:
[design-taint.md](design-taint.md), [design-taint-rules.md](design-taint-rules.md),
[design-value-rules.md](design-value-rules.md).

## Exception / Error Types

| Exception | When raised |
|-----------|-------------|
| `StubIndexNotFoundException(resource)` | `index.txt`, a listed document, or the psalm mapping resource is not on the classpath or under an extension directory |
| `StubIndexInvalidException(reason, cause?)` | The set load or merge fails for any other reason (commons-phpmodels cause attached), a bundled set ships without `provenance.yaml`, a generated-set rule is violated, a conditional entry declares a signature, or a class alias collides with another class key ([alias-key step](spec-merge.md#steps)) |
| `IllegalArgumentException` | A lookup name is not a PHP identifier spelling (raised by the commons-phpmodels subject creator) |

First access to `PhpStubs` loads the five default roots. [`BundledSets`](design-lookup.md#bundledsets-object) reads the catalog and the vocabulary without them. Failures loading consumer Document Sets surface from `with`, and failures loading selected Library Sets surface from `withLibraries`.

## Validation Rules

- Format validation — YAML strictness, subject spellings, signature shape,
  arity against the parameter list and the condition's positions, declared
  types, vocabulary references, mapping totality — is commons-phpmodels'
  and is not repeated here.
- The generated-set rules run over the generated set before the fold; a violation
  fails the whole load.
- Duplicate detection compares subjects, so `Exception` and `exception` collide; root keyword constants follow the dependency-owned identity exception above.
- `index.txt` lists relative document paths, one per line, sorted; blank
  lines and `#` comments are skipped; a path listed twice fails the load
  (commons-phpmodels rule).
- The bundled `vocabulary.yaml` declares every name `VulnType` and
  `SourceKind` enumerate, and no other; the psalm mapping lists every kind the
  two psalm-named sets use.

## Open Gaps

- **Floating-point precision.** The generated `core.yaml` rounds
  `PHP_FLOAT_MAX`, `PHP_FLOAT_MIN`, `PHP_FLOAT_EPSILON` and the `M_*`
  constants to shorter decimals. Which producer can emit enough digits
  to recover the PHP value? For example, `M_PI === 3.141592653589793` is
  true in PHP, but the declared value is `3.14159265358979`.

- **Standalone model glossary.** The sink rule states “The conditional sink entries are `SimpleXMLElement::__construct`, `when: [_, _, true]`, and `header`, `when: [{caselessPrefix: 'Location:'}]`, a Caseless prefix condition.” The description of the `xss` tokenizer states “`text` is element content; the value states of each delimiter are a double-quoted, a single-quoted or an unquoted attribute value, where the state before an attribute value counts as unquoted” and “The script code is read by the Embedded language `javascript`”. The version of commons-phpmodels in `gradle/libs.versions.toml:10` lacks the Caseless prefix entry cited by `docs/glossary/glossary.md:33` and `docs/design-taint-rules.md:76-77` and the Output context and Embedded language entries needed by `docs/design-taint-rules.md:47-62`. Its `docs/glossary/glossary-models.md:35-40` goes from Condition to Value unit, and `docs/glossary/glossary-vocabulary.md:36-39` ends with Tokenizer state. Which definitions should the standalone documentation cite for these three terms?

[Resource and extraction coverage gaps](design-gaps.md) preserve the known constant, endpoint and producer limitations.
