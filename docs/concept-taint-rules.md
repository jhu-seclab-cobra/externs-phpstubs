# PHP Stubs — manual taint Document Set Concept

## 1. Context

**Problem Statement**
psalm's taint data misses sink Facts, sanitizer Facts, and source Facts
that published PHP analyses treat as standard: the Argus sink lists
[@argus-artifact], output builtins such as `echo`, callback-taking
builtins, LDAP and XPath queries, and data read through environment
functions, files, sockets and stored records. This library states them as one more
document set in the same format and the same names, so that the psalm
mapping serves both at the merge.

**System Role**
The taint rules document set is the third shipped artifact of this library: a
classpath root laid out by the commons-phpmodels document-set convention,
written by hand, kept in psalm's names, and merged after the taint set
under the same mapping into this library's `BuiltinRecord`s.

**Data Flow**
- **Inputs:** the Argus sink lists, the psalm kind names, and the list
  of builtin names this library declares (offline, reviewed by hand).
- **Outputs:** one document set: manifest, vocabulary additions, policy
  rows, and the sink, sanitizer, and source documents.
- **Connections:** Argus lists + review → taint rules document set →
  [commons-phpmodels set loader + this library's mapping] → merge,
  mounted above the taint set.

**Scope Boundaries**
- **Owned:** the set's files, the five names it adds to psalm's vocabulary,
  the choice of which subjects and ports it states, and the classpath root
  constant that names it.
- **Not Owned:** psalm's own assertions (the taint set), the Canonical
  Vocabulary and mapping ([concept.md](concept.md)), and any lookup over
  the set.

## 2. Concepts

**Conceptual Diagram**
```
Argus sink lists ──review──┐
psalm kind names ──────────┼──► taint-rules/
builtin name list ─────────┘    ├── index.txt
                                ├── vocabulary.yaml   (+ xpath, scheme, redirect; + external, path)
                                ├── policy.yaml       (input → xpath, scheme, redirect; external → every kind; path → every kind but scheme)
                                ├── sinks.yaml
                                ├── sanitizers.yaml
                                └── sources.yaml
merge: both taint sets → shared Vocabulary Mapping → Canonical Vocabulary
```

**Core Concepts**

- **Name:** [Document Set](https://github.com/jhu-seclab-cobra/commons-phpmodels/blob/d356ff45becb5983fc66ac544a00df6618ac224b/docs/glossary/glossary-sets.md#document-set).
- **Role:** Hand-maintained assertions cover endpoints and argument positions absent from the generated taint data.
- **Scope:** The taint vocabulary, policy and source/sink/sanitizer Models.
- **Relationships:** The format loader decodes each Document Set before Set Merge consumes it.

- **Name:** [Vocabulary Mapping](https://github.com/jhu-seclab-cobra/commons-phpmodels/blob/d356ff45becb5983fc66ac544a00df6618ac224b/docs/glossary/glossary-sets.md#vocabulary-mapping).
- **Role:** One translation serves generated and hand-maintained taint Models.
- **Scope:** Every name used by the generated and manual taint Models.
- **Relationships:** Mapped Models use Canonical Vocabulary names; explicit discards remove assertions without a remaining name.

## 3. Contracts & Flow

**Data Contracts**
- **With the taint Document Set:** The [validation rules](design-taint-rules.md#validation-rules) specify the Vocabulary needed without translation and the sink points a manual entry must retain.
- **With the merge:** this library loads the set with the same psalm
  mapping as the taint set, extended by the five names declared by the manual set.
  The [sink declarations](design-taint-rules.md#sink-declarations) pair the
  `echo` and `print` ports with the Tokenizer language for `scheme`, and
  the `header` port with `redirect` for a `Location:` line.
  The sanitizers that encode the characters that fix a scheme
  (`urlencode`, `rawurlencode`, `curl_escape`) and the value-typing
  sanitizers cover `scheme` and `redirect`; the HTML escapes do not.
  [Set Merge](spec-merge.md#edge-cases) determines which entry takes precedence.

**Internal Processing Flow:** Upstream data becomes Document Sets, which the lookup loads for callers; the owning [procedure and software mapping](design-taint-rules.md) specifies this concern’s processing.

## 4. Scenarios

- **Typical:** Argus lists `mail` with its additional-parameters argument
  as a command-injection sink. The sinks document states subject `mail`,
  port `argument(4)`, vulnerability type `shell`.
- **Boundary:** psalm states `readfile` as a `file` sink; Argus adds
  server-side request forgery and output. The taint rules entry states all
  three kinds, and the test proves it contains psalm's point.
- **Boundary:** `$_SERVER['REQUEST_URI']` is a `path` source and
  `$_SERVER['HTTP_REFERER']` an `input` source. Written at the start of an
  `href`, the second can open `javascript:`, the first cannot.
- **Interaction:** The Vocabulary Mapping translates `external` to `external-input` for `getenv` and `path` to `server-path` for the selected server keys.
  It translates `xpath` to `xpathi` for `DOMXPath::query`, `scheme` to `schemei` for `echo` and `print`, and `redirect` to `openredirect` for `header`.
  The translated Policy row for `external-input` enables the mapped Vulnerability types from the `external` row and omits discarded names.

Software structure: [design-taint-rules.md](design-taint-rules.md).

## Rationale and Rejected Alternatives

- **Choice:** Keep receiver-triggered deserialization outside the argument-port sink data. PHP 8 reads Phar metadata lazily; `Phar::getMetadata` and `PharFileInfo::getMetadata` deserialize when called, while merely opening a Phar path does not run `__wakeup`.
- **Rejected:** Treating the receiver as an argument would state a different input location. The sink format’s supported locations remain defined by commons-phpmodels; the exclusion is explicit in the resource’s provenance header.
