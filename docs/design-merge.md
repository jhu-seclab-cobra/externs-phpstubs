# PHP Stubs — Merge Design

Software structure of the mount and merge machinery behind
`BuiltinLookup`: how each document set becomes a `Mount`, how a `MountSequence`
threads the vocabulary and classifies failures, and how `SetMerge` folds the
mounts into records. Every type here is internal; the public surface is
[design-lookup.md](design-lookup.md). Fold algorithm:
[spec-merge.md](spec-merge.md). mount order and generated-set rules:
[design.md](design.md).

## Design Overview

- **Classes:** `Mount` (internal data class), `MountSequence` (internal
  class), `SetMerge` (internal class), `OverrideUnit` (internal enum)
- **External types (commons-phpmodels):** `DocumentSetLoader`,
  `DocumentSet`, `Document`, `ResourceOpener`, `VocabularyMapping`,
  `ModelEntry`, `PolicyRow`, `Vocabulary`, `TaintPolicy`, `Precedence`,
  `Verification`, `SetProvenance`, `DocumentSetException`
- **Relationships:** `MountSequence` produces `Mount`s in position order;
  `SetMerge.of` consumes them and builds one `BuiltinRecord` per subject.
  `PhpStubs` owns one mount list and one `SetMerge`.
- **Exceptions:** `StubIndexNotFoundException`, `StubIndexInvalidException`
  ([design.md](design.md) Exception / Error Types).
- **Dependency roles:** Builder: `MountSequence`. Data holder: `Mount`.
  Aggregate: `SetMerge`.

## Class / Type Specifications

### Mount (internal data class)

**Responsibility:** One set as mounted: its root, its position in mount order, its
verification, the Set Provenance its `provenance.yaml` states, the
vocabulary and policy rows it declares, and its entries,
each paired with the extension its document path yields (`.yaml` removed,
trailing `_<digits>` removed) for every mount validated as generated and `null` for other mounts.

**State/Fields:** `root: String`, `position: Int`, `verification: Verification` (the rank
input: the stated verification, or the fallback for a set without
`provenance.yaml`), `provenance: SetProvenance?` (null for a set without
`provenance.yaml`), `vocabulary: Vocabulary`, `policy: List<PolicyRow>`,
`entries: List<Pair<ModelEntry, String?>>`.

### MountSequence (internal class)

**Responsibility:** Append each decoded Document Set to the sequence and retain the accumulated Vocabulary.

**Method:** `mount(root: String, open: ResourceOpener, mapping: VocabularyMapping? = null, fallback: Verification? = Verification.MANUAL, generated: Boolean = false): MountSequence` returns the same sequence after appending one mount.

- `root` identifies the set in diagnostics and in its `Mount`. `open` reads paths relative to that root.
- `mapping` selects [mapped or unmapped loading](design.md#mount-order-private-bundledmounts-of-phpstubskt).
- `fallback` supplies Verification for ranking when Set Provenance is absent. A null fallback requires Set Provenance.
- `generated` enables generated-set validation and PHP extension derivation independently of Verification.
- A load failure naming a path that `open` reported absent raises `StubIndexNotFoundException`. Other format failures raise `StubIndexInvalidException` with the cause attached. Missing required provenance and generated-set violations raise `StubIndexInvalidException`.

### OverrideUnit (internal enum)

**Responsibility:** Identifies the [Override Unit](glossary/glossary.md#imported-terms) selected independently for a Matching Subject and Condition. The [fold](spec-merge.md#steps) selects an entry only for units it declares.

**Members:** `SIGNATURE`, `VALUE`, `SOURCES`, `SINKS`, `SANITIZERS`, `THROWS`, in record assembly order.

### SetMerge (internal class)

**Responsibility:** The fold of [spec-merge.md](spec-merge.md) and the
records built from its result. Built once per set sequence, immutable.

**State/Fields:** `vocabulary`, `policy`, one insertion-ordered map from a concrete `ModelSubject` subtype to its `BuiltinRecord` per declaration kind in mount order of each subject's first mounted entry,
whatever its rank, and the seven fact lists in record order. The class map
also holds the alias keys that the alias-key step of
[spec-merge.md](spec-merge.md#steps) adds.

**Construction:** `SetMerge.of(mounts: List<Mount>, precedence: Precedence = Precedence.DEFAULT)` returns the immutable merge. Conditional Signatures raise `StubIndexInvalidException`; alias collisions raise the same error. Record assembly, ordering and alias keys implement [Set Merge](spec-merge.md); canonical tries are populated only from final records with an effective Signature.

**Method:** `positionOf(fact: Fact): Int?` returns the position of the mount whose entry in force states a Fact of a record, or `null` for a Fact no record holds. Returns, flow and characters Facts read the Value unit; each other Fact kind reads its own unit. The entries in force are folded again on the first call and then kept, so a merge that is never asked for a position keeps only its records and the list of mounted entries.

The returns fact carries the selected value unit’s callback declarations and effects assertion. They are materialized with its return classification and replaced with that whole unit, never looked up by a second subject registry. Each mounted entry keeps its mount's `provenance`; the returns fact carries the effects assertion only when the provenance of the entry in force has Verification `MANUAL` ([spec-merge.md](spec-merge.md#steps)).

## Validation Rules

- Every mount's position equals its index in the sequence.
- The [mount order](design.md#mount-order-private-bundledmounts-of-phpstubskt) fixes which roots require Set Provenance.
- The generated-set rules and PHP extension derivation apply independently to every mount flagged generated, including selected Library Sets.
- `SetMerge.records` holds every declaration subject any mount states, and
  each subject appears in exactly one kind map; class-map key relations
  follow [model-lookup.md](model-lookup.md#relations).

## Exception / Error Types

`MountSequence` classifies load failures as [resource errors](design.md#exception--error-types) before merge construction. `SetMerge.of` rejects conditional Signatures and colliding Class alias keys during construction.
