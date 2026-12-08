# PHP Stubs — Value Rules Document Set Design

The classpath root and layout of the hand-maintained value rules document
set. Concepts: [concept-value-rules.md](concept-value-rules.md). The
opener and the taint set: [design-taint.md](design-taint.md).

## Design Overview

- **Classes:** `StubResources` (object; the `VALUE_RULES` constant only)
- **External types (commons-phpmodels):** `DocumentSetLoader`,
  `DocumentSet`, `SetProvenance`, `Verification`
- **Relationships:** `PhpStubs` mounts the set at position 1, unmapped
  ([design.md](design.md) mount order).
- **Exceptions:** none of its own.

## Class / Type Specifications

Resource roots and opener API: [StubResources](design.md#stubresources-object).

## Resource Layout

```
value-rules/
├── index.txt             # build-generated manifest: the fifteen area documents
├── provenance.yaml       # producer: externs-phpstubs review against the PHP manual; verification: manual
├── strings-transform.yaml, strings-inspect.yaml, strings-format.yaml
├── variable.yaml, array.yaml, filesystem.yaml, database.yaml
├── execution.yaml, funchand.yaml, encoding.yaml, environment.yaml
├── math.yaml, datetime.yaml, exceptions.yaml
└── spl.yaml
```

Every document carries a header naming the set and its PHP manual area.
Entries are flat: `subject`, optional `when`, `returns`, optional
`propagation`, optional `characters`, optional `callbacks`, optional `effects`. Callback declarations belong to the existing whole value unit and describe immediate invocation and its inputs; callable inspection or storage declares no immediate invocation. A hand-written entry can state `effects: []` for native behavior verified over its entire applicable domain; its review reason identifies the implementation and the domain covered. The assertion for `strlen` (`strings-inspect.yaml`) concerns the native length in bytes of the received PHP string; the assertions of `variable.yaml` concern the received PHP value of `boolval`, `gettype`, `is_array`, `is_null`, `is_numeric`, `is_string`, `floatval` and `intval`, over every value, and for `intval` whatever base the call passes (the warning `floatval` and `intval` raise for an object or an out-of-range float is a builtin warning that the analyzer's error model delivers to no user error handler); no other entry of the set states `effects`. A `propagation` flow into `return` can state `unchanged: true` where the PHP manual says the call returns the value at its from-port itself: `strval` and `array_reduce` for an argument, the date object functions and methods and `DirectoryIterator::current` for the argument or receiver that they modify and return; its review reason names that statement. Entries are sorted by subject spelling; a conditional entry
precedes the unconditional entry of its subject. A review reason is a `#` comment line
directly above the entry it justifies.

| Document group | Subject kinds | Content |
|----------------|---------------|---------|
| strings-* | function | length, comparison, search, hashing, transformation, formatting; `echo` and `print` |
| variable, array | function | conversions, type tests, `isset`, `empty`, `print_r` and `var_export` branches; the flows into and out of the callback of `array_map`, `array_filter`, `array_reduce`, `array_walk` and `usort` |
| filesystem, database, execution, funchand, encoding, environment, math, datetime | function, method | typed results and flow sets by PHP manual area, with the callback flows of `call_user_func`, `call_user_func_array` and `register_tick_function`; `eval`; the query methods of `mysqli`, `PDO`, `SQLite3` |
| exceptions | method | the message flow from the constructor's message argument into the receiver, and from the receiver into the `getMessage` result |
| spl | method | the stored value argument into the receiver, and the receiver into the element-returning methods of the SPL containers; the receiver is one abstract value, so a read of a container that ever held a tainted value is tainted; subclasses reach the rules through the declared parent |

## Validation Rules

- The set decodes with no context: it names no vulnerability type and no source kind, and
  its vocabulary and policy are absent.
- `provenance.yaml` decodes to verification `manual`.
- Every entry declares no signature, a `returns` section,
  and no taint section.
- Every entry stating `effects: []` carries a review reason naming the
  implementation and the domain covered; `strlen`, `boolval`, `floatval`, `gettype`, `intval`, `is_array`, `is_null`, `is_numeric` and `is_string` are the only such entries.
- Every subject is a function or method the generated set declares.
- No unconditional entry's unit equals the generated entry's unit for the
  same subject.
- A callback port names a parameter of the subject's merged signature whose
  type admits `callable`; what a callback port means is defined in
  [commons-phpmodels model.md](https://github.com/jhu-seclab-cobra/commons-phpmodels/blob/d356ff45becb5983fc66ac544a00df6618ac224b/docs/model.md) Port.
- The repository tests, not the consumer, prove the set decodes. Immediate invocation declarations additionally select callable array elements or trailing variadic operands; they are data, not per-name interpreter workers.

## Maintenance

The set is edited by hand. A new rule states one subject the generated set
declares, with the whole unit. A rule whose unit differs from the
generated one, or that narrows the declared return type, is checked
against the PHP manual and carries the reason as a comment; a rule the
manual shows the generated entry already states correctly is not
added. A subject the generated set lacks is a missing declaration documented in [extraction gaps](design-extraction.md#open-gaps), never a Value unit rule.

## Exception / Error Types

Set loading raises the errors specified in [the resource design](design.md#exception--error-types).
