# PHP Stubs — Concept

## 1. Context

**Problem Statement**
PHP static analyses must recognise builtin declarations they never see the
body of: whether a name is a builtin function, class, method, or constant,
which PHP extension provides it, what its signature looks like, what a
constant's value is, and which builtins psalm declares source Facts, sink
Facts, and sanitizer Facts for. This knowledge is extracted from upstream
sources and is independent of any analysis technique. The model format for stating it
exists in commons-phpmodels; what remains is the data, its merge into one
body of Facts, and a lookup that answers by PHP name in one vocabulary.

**System Role**
This library supplies generated and manual Document Sets and the lookup over their Set Merge; commons-phpmodels owns the format, decoding and validation.

**Data Flow**
- **Inputs:** PHP declarations and implementations, Psalm taint data, Argus lists and reviewed rules.
- **Outputs:** A lookup over the [bundled Document Sets](design.md#resource-layout) that supplies declarations and Facts in the Canonical Vocabulary.
- **Connections:** Extraction and review → Document Sets → Set Merge → lookup → consumers.

**Scope Boundaries**
- **Owned:** the generated model documents, the language-construct
  document, PHP extension placement, document discovery, the
  taint sets in psalm's names, the value rules set, every shipped set's
  provenance, the Canonical Vocabulary, the merge, and the lookup.
- **Not Owned:** the model format, the document-set convention, their
  validation, and condition matching (commons-phpmodels); a call's
  argument values, the rule for an undecidable condition, computing a
  call's result, and compiled artifacts (consumers).

## 2. Concepts

**Conceptual Diagram**
```
PHP stubs and C sources → extraction → generated declarations
Psalm taint data → extraction → generated taint assertions
Argus lists and manual review → taint rules and Value units

Declarations + rules + mapped taint assertions → Set Merge → lookup by PHP name
```

**Core Concepts**

- **Name:** [Model](https://github.com/jhu-seclab-cobra/commons-phpmodels/blob/d356ff45becb5983fc66ac544a00df6618ac224b/docs/glossary/glossary-models.md#model).
- **Role:** Models carry the declaration and assertion data imported from upstream sources.
- **Scope:** Builtin declarations and assertion-only Models.
- **Relationships:** The format loader decodes Models; Set Merge selects their units in force.

- **Name:** [Generated Layer](https://github.com/jhu-seclab-cobra/commons-phpmodels/blob/d356ff45becb5983fc66ac544a00df6618ac224b/docs/glossary/glossary-sets.md#generated-layer).
- **Role:** Reproducible generated data supplies the default declaration and taint assertions.
- **Scope:** Generated declarations and generated taint Models.
- **Relationships:** The extraction tools supply the Generated Layer; manual sets supply corrections.

## 3. Contracts & Flow

**Data Contracts**
- **With commons-phpmodels:** The format library validates Document Sets. [Resource errors](design.md#exception--error-types) distinguish a load failure from an absent name.
- **With a consumer:** An exact lookup within one declaration kind returns at most one record. The [lookup contract](concept-lookup.md#3-contracts--flow) assigns Condition matching to the consumer.
- **With the extraction tools:** The producers update existing documents. See [resource coverage](design-gaps.md) and [Signature extraction](design-extraction-signatures.md) for regeneration limits.

**Internal Processing Flow:** The [Set Merge algorithm](spec-merge.md) combines the producers’ Document Sets for lookup.

## 4. Scenarios

- **Typical:** an analysis meets `substr($s, 1)`. The lookup
  answers the record with extension `standard`, its signature, and the
  flow from the first argument to the result.
- **Boundary:** A generated Signature may retain a declared union type; a malformed declared type fails loading and must be corrected in its producer.
- **Interaction:** a consumer asks the record of `mysqli::query` for
  its sinks and receives one sink of the canonical SQL injection vulnerability type
  at the first argument, translated from psalm's `sql`. It asks `strlen`
  for its flow and receives the value rules entry's flow, the signature and
  extension staying the generated set's. The sets meet per subject, condition,
  and unit in this library's merge, never in the consumer.

Lookup: [concept-lookup.md](concept-lookup.md). Sets: [concept-taint.md](concept-taint.md), [concept-taint-rules.md](concept-taint-rules.md), [concept-value-rules.md](concept-value-rules.md).
Software structure: [design.md](design.md). Format semantics: commons-phpmodels [model-declarations.md](https://github.com/jhu-seclab-cobra/commons-phpmodels/blob/d356ff45becb5983fc66ac544a00df6618ac224b/docs/model-declarations.md).
