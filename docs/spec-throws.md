# PHP Stubs — Throws Algorithm

A [Procedure Summary](glossary/glossary-extraction.md#procedure-summary) for each [Handler](glossary/glossary-extraction.md#handler) accounts for direct calls up to each [Boundary Call](glossary/glossary-extraction.md#boundary-call).
The [format relations](https://github.com/jhu-seclab-cobra/commons-phpmodels/blob/d356ff45becb5983fc66ac544a00df6618ac224b/docs/model.md#relations) govern the throws Section. The [extraction design](design-extraction.md) identifies the source tables.

## Algorithm: Procedure Summary Fixpoint

### Problem

Input: the definitions of one php-src checkout — C functions, handler
macro definitions, function-like macros — and the builtin entries with
their Handlers. Output: per entry with a Handler, the set of exception classes its
Handlers may throw outside the Boundary Calls, or *open* when a Handler
throws an object no class set bounds. An unresolved expression or parameter at a root fails extraction. Correctness for a closed result: every class a direct
call chain from a Handler can throw through a throwing primitive is in the
set; a call through a function pointer is not followed
([design-extraction.md](design-extraction.md) Open Gaps).

A *summary element* is one of `class(C)`, `class_param(i, default)` (the
class entry the caller passes as parameter `i`), `object_param(i)` (the
object the caller passes), `unresolved` for an unknown class expression, or `open` for an unbounded object, each with a guard set of
`(parameter, truth)` pairs. A Procedure Summary is `(throws: summary elements,
creates: parameter → class summary elements, returns: class summary
elements)`.

### Steps

```
1. throws(definitions, entries):
    roots = { d : d defines a Handler of some entry }
    graph = reachable(roots)                      # direct calls and function names used as values
    summaries = {}                                # definition → Summary, initially empty
    for component in tarjan(graph), callees first:
        repeat
            for d in component: summaries[d] = evaluate(d, summaries)
        until no summary changed
    for entry in entries with at least one Handler:
        elements = union of throws over all definitions of all its Handlers
        if any element is class_param, object_param or unresolved: fail extraction
        if any element is open: omit the throws Section
        else: emit the sorted set of folded class names, including the empty set

2. evaluate(d, summaries):
    for call in d.calls:                          # guards: enclosing if-conditions testing a parameter
        if call is object_init_ex(target, ce): created[target] ∪= class_elements(ce)
        elif call is a Boundary Call: skip
        else for callee in resolve(call): created[call.args[i]] ∪= creates of callee at i, instantiated
    for call in d.calls:
        if call is a class throw primitive (ce, default): raise class_elements(ce, default)
        elif call is an object throw primitive (obj):     raise object_elements(obj)
        elif call is a Boundary Call:                     raise the classes its specifiers throw
        else for callee in resolve(call):
            for t in summaries[callee].throws: raise instantiate(t, call)
    returns = class_elements of each returned expression when d returns a class entry

3. instantiate(t, call):
    for (i, truth) in t.guards:
        a = call.args[i]
        if a is a literal: drop t when a's truth ≠ truth; else continue
        if a is a parameter p of the caller: guard (p, truth)
    drop t when its guards test one parameter both ways
    class_param(i, dflt) → class_elements(call.args[i], dflt); object_param(i) → object_elements(call.args[i])

4. class_elements(e, default):
    NULL → class(default) if supplied, otherwise none; a parameter i → class_param(i, default);
    c ? x : y → both; Z_OBJCE(o) → object_elements(o) excluding object_param, or unresolved if none remain; a local → its assignments;
    a registered class entry variable → class(its PHP name);
    a call → the returns of its callees, instantiated; else → unresolved

5. object_elements(o):
    NULL → none; created in d → the created class elements; a parameter i → object_param(i); else → open
```

`resolve(call)` is the caller's own file first, else every header or
non-static definition of that name. A function name used as a value is a
call with unknown arguments, so a callback the body registers is entered.

### Edge Cases

- `zend_replace_error_handling(EH_THROW, ce, …)` throws `ce` for a later
  diagnostic; any other mode throws nothing.
- A Handler passing `NULL` to `zend_throw_error` throws `Error`; to
  `zend_throw_exception*`, `Exception`.
- `Z_PARAM_PATH` and the `p`/`P` format specifiers throw `ValueError` for a
  string holding a NUL byte; `Z_PARAM_CLASS` and `C` throw `TypeError` for
  a name that is no class. Every other binding throw is excluded.
- A guard tested with a literal at the call (`php_x(…, 1)` against
  `if (!throw_on_error)`) keeps or drops the summary element at that call.
- `assert` and `Generator::throw` throw the object their caller passes:
  the object has no known class bound, so the entry keeps no throws Section. A parameter still awaiting substitution at a Handler root instead causes extraction to fail.
- Every conditional-compilation branch is kept, so a class thrown under
  one configuration only (a debug build) is in the set.
- A value test the guard rule does not read (`if (ZEND_LONG_INT_OVFL(x))`)
  keeps the summary element: the set over-approximates.

### Invariants

- A summary only grows during the iteration of its component: every rule
  is monotone in the callee summaries.
- Callee components are final before their callers are evaluated.
- A Boundary Call is never entered; its specifier classes are its only
  contribution.
- Two runs over one checkout yield equal results.

### Termination

- Summary elements are drawn from finite sets: the classes and class entry variables
  of the checkout, the parameter indices, and the guard pairs of finitely
  many parameters. A component's summaries grow monotonically within
  that finite set, so each fixpoint iteration ends.

### Complexity

Reading is O(S) for source bytes S. If component c takes I_c iterations and one evaluation visits C_c calls with at most T_c summary elements per callee, summary transfer work is O(sum_c I_c C_c T_c), excluding expression-resolution work charged by the evaluator. Additional storage is O(S + G + H), with G the call graph representation size and H retained summary data. With P guard parameters there are at most 3^P consistent partial truth assignments for each unguarded summary element; this gives a finite termination domain, not a source-linear runtime claim.

### Example

```php
<?php
function numbers() { yield 1; }
$iterator = numbers();
foreach ($iterator as $number) {}
iterator_to_array($iterator);
```

The finished generator raises `Exception` through an indirect native call that the current extractor does not follow. The exhaustive throws meaning stays unchanged; [the extraction gap](design-extraction.md#open-gaps) records the missing class and mechanism. This example does not establish a complete extracted assertion.
