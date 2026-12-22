# PHP Stubs — Handler Extraction Design

The handler concern of [Hierarchy Extraction](design-extraction.md).
Algorithm: [Effective Handler Extraction](spec-extraction-handlers.md).
Format: [handler types](https://github.com/jhu-seclab-cobra/commons-phpmodels/blob/d356ff45becb5983fc66ac544a00df6618ac224b/docs/design-declarations-handlers.md).

## Design Overview

- **Modules:** `php_src`, `php_src_c`, `extract_hierarchy`, and the handler
  modules, one per stage of the extraction: `handler_memory` and
  `handler_values` (abstract memory and values), `handler_index`,
  `handler_expr`, `handler_machine`, `handler_prims` and `handler_world` (the
  machine that runs C bodies), `handler_requests` (the requests the engine
  makes), `handler_minit` (class registration), `handler_create` (object
  creation), `handler_summary` (request summaries), `handler_sites`, `handler_tables`
  and `handler_render` (write-site dispositions, table alternatives, the
  rendered field), and `handler_facts` (the driver).
- **Relationships:** tools import the shared `php_src` surface, which imports
  no producer. The shared C source/macro/definition/registration reader is `php_src_c`. The handler modules extend
  the existing procedure-summary mechanism for this extraction concern, and
  only `handler_facts` and `extract_hierarchy` are entry points of other tools.
- **Dependency roles:** shared source identity, parsing and registrations belong
  to the reader; table/result extraction belongs to the hierarchy producer;
  throws semantics remain with the throws producer; YAML validation belongs
  to commons-phpmodels. The complete signature remains one Override Unit.
- **Errors:** `ExtractionFailure` identifies source failures. The Signature writer rejects unowned fields with `ValueError`.

## Class / Type Specifications

- Source, macro, definition and registration values are shared reader data.
  Reader extension preserves branch provenance instead of imposing a
  last-write order on mutually exclusive configurations. The throws view
  retains its decided boundaries and output.
- Each definition retains its enclosing conditional-compilation provenance.
  A handler target summarizes every matching definition; all of their normal
  exits contribute, and an incomplete alternative leaves the request unknown.

### Lexical bindings

`Compiler` retains each declaration as a distinct `Local` and each
  instruction's visible bindings and enclosing block scopes in `Instruction`.
  A declarator becomes visible before its initializer; earlier references use
  the binding visible at their source position. Blocks and for scopes retain
  hidden ancestors and end their locals' lifetime on every outgoing path,
  including break, continue and goto. Jumping past an initializer leaves that
  declaration unread, rather than selecting an enclosing homonym.

Conditional-compilation alternatives start with the same enclosing visibility.
  Equal `Local` bindings omit their configuration only when the compiler proves
  identical configuration-independent branch effects: matching parsed statements
  without input reads, calls, indirect memory access, nested source groups or unread code.
  Otherwise `ConditionalBinding` retains the choice even when its leaves share
  one `Local`, preserving initialized-value correlation through later reads and
  retries. A non-exhaustive group includes its enclosing alternative in this
  comparison. The configuration rules belong to
  [signature extraction](spec-extraction-signatures.md).

`Configuration` stores the source choice in a region of its owning scope.
  The state carries that choice through subsequent instructions and checkpoints;
  an alternative choice is narrowed in the same region before the instruction
  runs. Declarations of the same name in the same block share that block's binding.
  Instructions resolve only the conditional bindings their expressions reference,
  including sizeof operands and nested statement expressions. A group whose
  bindings are never referenced after it retains no configuration region.

`Frame` selects these bindings over its parameters or enclosing statement
  expression's bindings, using the existing regions, arrays and type lookup.
  Leaving a scope drops its local regions; assignments through surviving
  aliases and aggregate copies retain their own identities. A return reads
  its value before releasing locals. Statement expressions restore the enclosing
  bindings on normal and interrupted exits. Instruction checkpoints include
  those same bindings and created regions; no producer owns another name map.

### Shared summaries

Handler summaries use the existing summary mechanism with the finite
  data named by the extraction specification; they are offline working data,
  never a second runtime handler store. `php_src_c.definitions.ProcedureSummaries`
  owns the callee-first SCC iteration and completed-result table for both
  producers. C no-return declarations have no normal exit; source sizes
  compare by type name. The throws evaluator supplies its existing domain; the handler
  evaluator supplies guarded return/memory-effect alternatives. `Summarizer`
  classifies request exits and has no separate summary cache.

Direct-call inputs use the shared driver's explicit continuation stack.
  The caller suspends at its current instruction while a callee completes;
  retry restores that instruction's state and lexical bindings, without
  rerunning completed instructions. An acyclic input with completed callees is
  completed immediately; recursive inputs retain the current outcome set
  until component iteration stabilizes. A permanently incomplete
  outcome releases its dependencies, and unfinished unreachable inputs are
  discarded rather than cached as completed results.

### Summary inputs and effects

Handler procedure inputs retain globals and the memory reachable from their
  arguments. Reachable local and allocated regions are renamed by argument
  position, preserving aliases. Effects are renamed back onto the current
  caller; unrelated caller locals are never read from a cached summary.
  Sizes and aggregate values have value identity. Conditional aggregate
  copies join each member with its source guards. Unknown calls invalidate
  canonical argument locations just as they invalidate caller locations.

### Working-state bounds

The machine bounds its working states without dropping an outcome. States
  that reach one join point with the same event history, pending exception and
  lexical configuration are joined into one whose differing cells are alternatives; outcomes of one
  expression whose states are equal become one outcome whose value is the
  alternatives of their values; the exits of a call with one history are
  joined the same way. A call that exceeds its step or pending-state budget
  yields no summary, so its facts are omitted, never emitted empty.
  Value alternatives, binary operand combinations and called definitions are
  processed in full; batching chooses joins and never discards a remainder.
  Direct-call evaluation retains the machine's existing step slice and
  unknown-call transfer when that slice is exhausted. A later proved write
  can establish an output; the unknown transfer alone establishes no kind.
  Total request exhaustion discards unfinished summaries.

## Function Specifications

- `read_handler_tables(program, declarations)` reads the shared C program and class declarations under the [extraction specification](spec-extraction-handlers.md). It returns `(tables, report)`. The map `tables` associates each folded class name with a list of effective tables, and `report` is a `Report`. Unreadable mandatory source raises `ExtractionFailure`.
- `Entry.with_signature(block, owned_fields)` — takes a complete rendered Signature block and owned field names, returns rewritten entry text, and enforces [field ownership](#exception--error-types). It replaces only the explicitly
  owned keys and inserts a missing signature; preserves every unowned field
  and every other entry byte, including comments, nested values and EOF.
  Signature-level comments and blank lines between fields are unowned spans;
  replacing or removing an owned field retains those spans in place.
  The hierarchy producer owns `classifier`, `parent`, `interfaces`, `name`, `aliases`, `isFinal` and `handlers`. Stub-only declarations supply hierarchy information but establish no registered finality or handler table.
- Hierarchy regeneration recomputes owned generated facts from source; an
  old generated handler value is not evidence for preserving it unchanged.
  Source-external entries keep their existing fields and bytes.
- An unresolved output type or a successful exit without a proved output
  leaves the request unestablished. ANY requires a known non-scalar tag or
  an output derived from an operand or effective method, not unread analysis.
- Source summaries use the registered class's effective methods; hypothetical
  descendant methods remain ordinary calls admitted by the dispatch descriptor.
- A comparison request can close its NUM bound after a proved normal exit:
  the C return protocol excludes every other kind. This request projection
  has a distinct key from a callee's complete return/effect summary, and its
  early closure discards unfinished callees. Opaque instructions prevent
  early closure, including opacity in nested statement expressions. The existing
  statement parser records each `ParsedBlock`'s nested opacity while reading
  statements; type-word and other tuple payloads do not mark source opaque.
  The source index retains the property in `Compiled`, including separately
  compiled inline blocks. Proving no normal exit still requires the full fixpoint.
- The producer reads cast type tags and operation opcodes from engine dispatch sites.
  The decoder checks each token against [`HandlerRequest`](https://github.com/jhu-seclab-cobra/commons-phpmodels/blob/d356ff45becb5983fc66ac544a00df6618ac224b/docs/glossary/glossary-handlers.md#handlerrequest) and its slot.
  Comparison takes no request token.

## Exception / Error Types

- `ExtractionFailure`: malformed or conflicting declarations, unclassified
  mandatory writes/selections, unresolved mandatory targets/result paths,
  or a changed/unreadable admitted semantic primitive.
- `ValueError` arises when `Entry.with_signature` receives a field outside `owned_fields`.
- Deliberately unavailable external coverage remains missing; COM's absence
  in one build does not erase its source-backed facts.
