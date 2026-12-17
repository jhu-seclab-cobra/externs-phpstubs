# PHP Stubs — Extraction Design

The offline producers that rewrite the generated set from
php-src [@php-src]. Concepts: [concept-extraction.md](concept-extraction.md). Throws
algorithm: [spec-throws.md](spec-throws.md). Resource layout and generated-set
rules: [design.md](design.md).

## Design Overview

- **Modules:** `tools/php_src.py` (shared reading, placement, and
  writing), `tools/extract_hierarchy.py`, `tools/extract_signatures.py`,
  `tools/extract_members.py`, `tools/compile_facts.py` (the call compiler's facts, read by
  `extract_signatures.py`), `tools/named_extras.py` (argument reception),
  `tools/extract_throws.py`; Python 3 standard
  library only. The test
  oracle `tools/reflect.php` runs on a PHP build, not over php-src.
- **Relationships:** each Python producer imports `php_src`; `php_src` imports no tool.
  The four producers run in the order below, because each reads what the earlier one
  wrote: a method joins its class's document, and a throws element names a
  declared class.
- **Errors:** on `ExtractionFailure`, a producer prints `<tool>: <reason>` naming the php-src file or
  the subject, exits with status 1, and leaves the documents as the last
  completed write left them.
- **Dependency roles:** Readers and writers: `php_src`. Each producer has one `main`.

The four commands `extract_hierarchy.py`, `extract_signatures.py`,
`extract_members.py` and `extract_throws.py` each take `--php-src <root>` (a checkout at tag `php-8.5.11`) and
`--models <models dir>`, write the generated documents under `models/` in
place, and never write `language/`, `manual/`, or `provenance.yaml`.
Output is deterministic, and a second run over its own output changes
nothing.

## Function Specifications

### php_src (module)

| Function | Input | Output and behavior | Errors |
|----------|-------|---------------------|--------|
| `source_files(root, suffixes)` | Checkout root and suffix tuple | Sorted file paths excluding `tests`, `zend_test`, `dl_test`, `skeleton` | Filesystem errors propagate |
| `resolve(name, namespace, imports)` | A PHP class spelling and namespace/import context | Resolved spelling, without case folding | No domain error |
| `extension_of(source)` | php-src-relative path | `ext/<directory>` maps to that directory; `Zend` maps to core; `main`/`sapi` map to standard | `ExtractionFailure` for an unmapped top directory |
| `generated_documents(models)` | Models root | Sorted YAML paths excluding `language`, `manual` and set documents | Filesystem errors propagate |
| `document_extension(path)` | Document path | Filename stem with numeric split suffix removed | No domain error |
| `placement(models, extension)` | Models root and extension name | Last generated path of that extension, or a destination path at the root; creates no file | Filesystem errors propagate |
| `relocate(models, extensions, tool)` | Model root, subject-key/extension map, producer name | Moves entries to extension paths, removes empty documents, returns moved-entry count | I/O errors propagate |
| `entries(text)` | One document’s text | List of entry spans from one subject header to the next | No domain error |

`append` owns creation of a destination document and its generated header; `placement` only chooses the path. The declaration readers and writers remain shared by hierarchy, signature, member and throws extraction.

### extract_hierarchy.py

Class entries take declaration fields and established effective handler facts
from php-src. The producer interfaces are in
[Handler Extraction](design-extraction-handlers.md); its source-mapping
algorithm is in [Effective Handler Extraction](spec-extraction-handlers.md).

| Input | Yields |
|-------|--------|
| `**/*.stub.php` | each class, interface, enum, and trait with its namespace, modifiers, `extends`, and `implements` names, folded; its name as declared; the `@alias` tags of its doc comments |

- Each generated class entry php-src declares is relocated to its
  extension, then gets the classifier, parent, interfaces, class name, class
  aliases, final-class status and established effective handler facts of its
  declaration; its other lines
  stay. Inputs, preservation and failures: [Handler Extraction](design-extraction-handlers.md).
- An enum's interfaces end with `unitenum`, and with `unitenum`,
  `backedenum` when it declares a backing type: the interfaces the engine
  appends to every enum (`ENUM_INTERFACES`, `BACKED_ENUM_INTERFACES`,
  constant tier, read off `zend_enum_add_interfaces` in `Zend/zend_enum.c`).
- Each php-src class-like declaration no models document declares is
  added to `placement` of its extension.
- A class php-src does not declare (a PECL class) keeps its entry.
- A class's class aliases come from the `@alias` tags of the doc comments
  directly before its declaration, read with the line and tag parsing of
  the stub generator: every attached doc comment is read, each `@alias`
  tag needs a value even when a later tag has one, and the last `@alias`
  tag selects the alias. The selected value must be a class spelling; one
  leading `\` is dropped and the rest is folded.
- Class signature field definitions:
  [commons-phpmodels declaration types](https://github.com/jhu-seclab-cobra/commons-phpmodels/blob/d356ff45becb5983fc66ac544a00df6618ac224b/docs/design-declarations.md#signatureinfo-sealed).
- Conflicting source hierarchies, class names or class aliases, or
  incompatible declared final modifiers, fail. Registered flags establish finality independently of classifier;
  source-defined enum restrictions are not rewritten as a FINAL flag.

### extract_signatures.py

Reads every function and method declaration of the stubs and the call
compiler and builtin argument parsing of php-src, and rewrites each generated entry's signature. Inputs,
outputs and rules: [design-extraction-signatures.md](design-extraction-signatures.md).

### extract_members.py

Reads every class-like body of the stubs and adds the typed property and typed class constant entries of
php-src to the generated documents. Inputs, outputs and rules:
[design-extraction-signatures.md](design-extraction-signatures.md#member-producer).

### extract_throws.py

| Input | Yields |
|-------|--------|
| `**/*_arginfo.h` function entry tables (`ZEND_FE`, `ZEND_ME`, `ZEND_RAW_FENTRY`, the frameless tables) and class registrations | each registered function and method with its Handlers |
| `**/*.{c,h,cpp,cc}` | C function definitions, handler macro definitions, and function-like macros, conditional-compilation branches kept |

- **Output:** each generated function or method entry with at least one
  Handler gets the line `  throws: [<classes>]` as its last line, the
  classes folded and sorted, `[]` for none. An entry whose Handlers throw
  an object the caller supplies gets no line and is printed. Every other
  generated callable entry keeps no `throws` line: this tool owns the
  line in generated documents. A method table no class registration
  names is printed and keys no entry.
- **Tables (constant tier, each naming the php-src header it reads):**
  the handler-defining macros, the throwing primitives and their class or
  object argument, the object creation primitive, the binding prefixes and
  the specifiers that throw beyond the declared type, the user-code
  entries, the diagnostic prefixes, and the conversion prefixes of
  `Zend/zend_operators.h`.
- **Fails** when a class expression no rule resolves reaches an entry,
  when a throws element names a class no generated document declares,
  when a Handler has no definition, or when a source brace is unbalanced.

### reflect.php

The test oracle of the generated set: `php tools/reflect.php` on a PHP
8.5.11 build prints the fixture for `externs-phpstubs/src/test/resources/reflection/php_8_5_11.tsv`, one
sorted tab-separated line per internal declaration the build reflects.

| Line | Fields |
|------|--------|
| `function` | folded name, return type, parameters |
| `method` | folded `class::name` of each method the class itself declares, return type, parameters |
| `class` | folded name, folded parent or `-`, every interface folded, sorted, comma-joined, or `-` |

- A parameter is `<name> <type> <flags>`, the flags drawn from `o`
  (optional), `r` (by reference), `v` (variadic), `-` for none. An
  omitted type is `mixed`; a return type falls back to the tentative one.
- `ReflectionOracleTest` reads the fixture and checks the bundled set:
  function lookup or method lookup over the class, its parents and its interfaces
  must find each reflected callable outside the [undeclared set](#open-gaps).
  The test requires that set to match the missing callables exactly. Every declared
  signature admits the reflected one (the rule a kept variant obeys,
  `iterable` read as `Traversable|array` as PHP compiles it); every
  reflected class carries the reflected parent and transitive interfaces.

## Exception / Error Types

| Failure | When |
|---------|------|
| Unreadable declaration | A stub header, parameter, return type, or property declaration no rule reads |
| Invalid class alias | An `@alias` tag has no value, or the selected value is outside the class-spelling grammar |
| Conflicting declarations | Two stubs, or two variants, declare one subject and neither subsumes the other, or declare one property or class constant with different types |
| Undeclared class | A method's or a member's class, or a throws element, is declared by no generated document |
| Unresolved class | A class expression no rule resolves reaches an entry's throws |
| Unknown entry macro | A function entry table uses a macro outside the known set |
| Undefined Handler | An entry names a Handler no C source defines |
| Unbalanced source | A C source holds a brace no brace closes |
| Propagation without a port | Every propagation element of an entry names an argument position its php-src signature lacks |

## Caller Examples

```text
python3 tools/extract_hierarchy.py --php-src /path/to/php-src --models /path/to/models-copy
python3 tools/extract_signatures.py --php-src /path/to/php-src --models /path/to/models-copy
python3 tools/extract_members.py --php-src /path/to/php-src --models /path/to/models-copy
python3 tools/extract_throws.py --php-src /path/to/php-src --models /path/to/models-copy
```

Read the rewritten model documents and extractor diagnostics after each command.

## Open Gaps

- **Indirect calls.** How should the extractor cover native indirect calls while preserving the format’s exhaustive assertion? The model asserts that a class outside an entry's
  throws section is never thrown by it ([commons-phpmodels model.md](https://github.com/jhu-seclab-cobra/commons-phpmodels/blob/d356ff45becb5983fc66ac544a00df6618ac224b/docs/model.md),
  Relations). `extract_throws.py` follows calls by name only; a call
  through a struct member or a function pointer (object handler tables,
  class entry hooks such as `get_iterator`, stream wrapper operations,
  C++ member calls) is not followed, so a class only such a call throws is
  missing. Example: `iterator_to_array` over a finished generator throws
  `Exception` ("Cannot traverse an already closed generator") through
  `zend_generator_get_iterator`, and its section names `error` and
  `typeerror` only. Candidate: resolve such a call to every function
  stored into a field of the same struct type (multi-layer type analysis).
- **`Closure::__invoke`.** How should the producer declare this engine-generated callable? The engine attaches it to every closure object
  at call time; no stub declares it, so no entry exists and the oracle
  test lists it as the one undeclared reflected callable.
- **PDO driver methods.** How should driver-attached methods acquire Handler roots? php-src declares `PDO_PGSql_Ext` and
  `PDO_SQLite_Ext` as stub-only pseudo classes whose methods PHP attaches
  to a `PDO` object of that driver; no class registration names their
  method tables, so their entries keep no `throws` line and
  `extract_throws.py` prints the two tables.
