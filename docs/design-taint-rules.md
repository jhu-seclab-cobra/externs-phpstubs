# PHP Stubs — Taint Rules Document Set Design

The classpath root and layout of the hand-maintained taint rules document set.
Concepts: [concept-taint-rules.md](concept-taint-rules.md). The opener and the taint
set: [design-taint.md](design-taint.md).

## Design Overview

- **Classes:** `StubResources` (object; the `TAINT_RULES` constant only)
- **External types (commons-phpmodels):** `DocumentSetLoader`,
  `DocumentSet`, `VocabularyMapping`, `Vocabulary`
- **Relationships:** `PhpStubs` mounts the set at position 4 under
  `PSALM_MAPPING` against the accumulated canonical vocabulary
  ([design.md](design.md) mount order).
- **Abstract:** `ResourceOpener` supplies the resource streams. The set defines no abstract type.
- **Exceptions:** [Mount failures](design-merge.md#mountsequence-internal-class) apply to this set.
- **Dependency roles:** `StubResources` supplies the root and opener. `MountSequence` passes the opener to the commons-phpmodels decoder with the shared Vocabulary Mapping.

## Class / Type Specifications

Resource roots and opener API: [StubResources](design.md#stubresources-object).

Source assertions: [@argus-artifact; @modern-php-security].

## Resource Layout

```
taint-rules/
├── index.txt          # build-generated manifest: sanitizers.yaml, sinks.yaml, sources.yaml
├── provenance.yaml    # producer externs-phpstubs review of Argus, the PHP manual and Synacktiv sec4dev 2020; verification manual
├── vocabulary.yaml    # kinds xpath, scheme, redirect; source kinds external, path
├── policy.yaml        # input gains xpath, scheme, redirect; external every input kind; path every external kind but scheme
├── sinks.yaml         # Argus, constructor, loader, stream-wrapper and redirect sinks; existing ports and kinds
├── sanitizers.yaml    # sanitizer facts psalm lacks: shell, html, sql, file, value-typing sanitizer facts for every kind; checks
└── sources.yaml       # `input` for request data psalm does not taint, `$_SERVER` split by key into `path` and `input`; `external` for environment functions and stored data
```

Two canonical declarations own a Tokenizer language over HTML text; only the
format's byte transition function is provided.

- `schemei` finds URL start. Its six target states cover the leading URL position
  before a bare value or inside either quote form, including an unfinished ASCII
  scheme name. The recognized attributes are `href`, `src`, `action`,
  `formaction` and `xlink:href`. The language names no output context and reads
  the text of a script block as markup, since a script can write a link into the
  document.
- `xss` names the output context of a value and has no target state. `text` is
  element content; the value states of each delimiter are a double-quoted, a
  single-quoted or an unquoted attribute value, where the state before an
  attribute value counts as unquoted. The states follow the tokenizer of the HTML
  Standard for a browser that runs scripts. The text of `iframe`, `noembed`,
  `noframes`, `noscript`, `style`, `textarea`, `title` and `xmp` is element
  content in which no tag opens before the end tag of the same element. A
  `<script>` start tag opens a script block, which the next end tag of the
  element closes, whatever the script code before it; after `<!--` in the block, a
  `<script` start tag takes the end tag that follows it, until `-->`. The script
  code is read by the Embedded language `javascript`: a string literal in quotes
  is the context of the attribute value in the same quotes; a backslash escapes
  the next character, and a line end without one closes the literal. Code,
  template literals and comments are script code. A `/` that opens no comment
  divides or opens a regular expression literal, so the rest of its line names no
  context. Every other state names none.
- Between `<svg>` and `</svg>`, the language of `xss` reads the elements named above
  as ordinary ones, whose content holds tags. An element inside `<svg>` can hold
  HTML (`desc`, `foreignObject`, `title`), and which end tag then leaves the
  `<svg>` element depends on every element still open, which the states do not
  hold. After one of these three, an element named above, a nested `<svg>` or
  `<math>`, or a CDATA section inside `<svg>`, and after a `<math>` start tag, the
  rest of the text is therefore read with ordinary elements only, and an end tag
  there ends at its first `>`.

A script element the browser does not run, the code inside `${…}` of a template
literal, a `<!--` that opens a line comment in script code, a script element inside
`<svg>` or `<math>`, and the text of the elements above after a `<math>` or such an
`<svg>` element are outside `xss`. `schemei` also reads the text of the elements
above as markup.

The sanitizer fact of `strip_tags` lists one context: `html` in element content
only, since the result keeps quotes, `=` and white space. Five `filter_var`
facts, described below, list every context. The HTML encoders list none. Their safe contexts depend on `flags`, whose default is a
constant expression the generated signature leaves without a value, so a flags
condition cannot tell an omitted `flags` from `ENT_COMPAT`.

Every document carries a header naming its provenance. The manual documents extend the [generated entry forms](design-taint.md) with the invocation operation, conditional sinks and sources selected by key.
The conditional sink entries are `SimpleXMLElement::__construct`, `when: [_, _, true]`,
and `header`, `when: [{caselessPrefix: 'Location:'}]`, a [Caseless prefix](https://github.com/jhu-seclab-cobra/commons-phpmodels/blob/e20ddf87a9b93e4331d9764fe98cc854a757eb94/docs/glossary/glossary-models.md#caseless-prefix) condition.
Digest sanitizers for `md5`, `sha1`, `hash` and `hash_hmac` require `binary` to be false,
including its omitted default. Entries are sorted by subject spelling.
Five `filter_var` rows restate the conditions and the `html` kind of the generated ones and list every context
for it: `FILTER_VALIDATE_INT`, `FILTER_VALIDATE_BOOL` and `FILTER_VALIDATE_FLOAT` return a number, a boolean,
false or null, and `FILTER_SANITIZE_NUMBER_INT` and `FILTER_SANITIZE_NUMBER_FLOAT` keep digits and signs, so the
rows of these two cover `scheme` as well. An `options` array can name a `default` that a failed validation returns
unchanged, and `FILTER_REQUIRE_ARRAY` returns an array with the keys of the argument
([gap](design-gaps.md)). The other kinds therefore stand in further rows, which require `options` to be 0, its
omitted default, or a listed flag:

- The three validations cover the kinds of `intval`, also with `FILTER_NULL_ON_FAILURE`.
- The two number filters cover the same kinds but `sql`, since `--` starts a comment in a query.
- `FILTER_SANITIZE_NUMBER_FLOAT` with a sum of the flags that keep `.`, `,` and `e` leaves out `callable`,
  `include`, `ssrf`, `file` and `xpath` as well: its result can be `..`, an address of digits and dots, or a name.

| Document | Subject kinds | Content |
|----------|---------------|---------|
| sinks.yaml | function, method, operation | Argument sinks and the invocation selector, specified below |
| sanitizers.yaml | function | Result entries list applicable kinds. The lists for `intval` and nonbinary `md5` omit `user_secret` and `system_secret`. Checks on `argument(0)` use `accepts: true` with `types` for type predicates or `within` for character bounds. |
| sources.yaml | variable, function, method | one declaration per subject producing `input`, `external` or `path`; `$_SERVER` holds two declarations split by `keys` |

The initial contents of `$_ENV` represent the process environment and carry
no source Fact. The functions `getenv` and `apache_getenv` carry the Source
kind `external`, which maps to `external-input`.

## Sink declarations

Each row below states the dangerous input consumed by the builtin. Receiver-triggered sinks are omitted because an argument port does not identify a receiver. The invocation operation consumes `callee`. Path/URL readers use `ssrf` when PHP sends a request to the supplied URL, independent of whether raw bytes return; write-only paths gain no request sink.

| Builtins | Port | Kinds and condition |
|----------|------|---------------------|
| `echo`, `print` | `argument(0)` | `scheme` at a URL-start Tokenizer state |
| `finfo::__construct` | `argument(1)` | `file` |
| `SoapClient::__construct` | `argument(0)` | `ssrf` |
| `SimpleXMLElement::__construct` | `argument(0)` | `ssrf`, `file` when `dataIsURL` is true |
| `header` | `argument(0)` | `header`, `redirect` when the line starts with `Location:`, ASCII letters compared without case |
| `simplexml_load_file`, `tidy_parse_file`, `tidy_repair_file` | `argument(0)` | `ssrf`, `file` |
| `Dom\HTMLDocument::createFromFile`, `DOMDocument::load`, `DOMDocument::loadHTMLFile` | `argument(0)` | `ssrf`, `file` |
| `XMLReader::fromUri`, `XMLReader::open`, `tidy::__construct`, `tidy::parseFile`, `tidy::repairFile` | `argument(0)` | `ssrf`, `file` |
| `DOMDocument::schemaValidate`, `DOMDocument::relaxNGValidate` | `argument(0)` | `ssrf`; schema validation exposes content as validation/error output |
| `XMLReader::setSchema`, `XMLReader::setRelaxNGSchema`, `SoapServer::__construct` | `argument(0)` | `ssrf`; schema/WSDL content is not returned as raw bytes |

## Stream-Wrapper Readers

These file builtins read the path through stream wrappers. Their hand-maintained
entries contain `ssrf` and `file` on the port below, together with their other declared sink points.
Kinds use the taint set's spelling; the mapping exposes `file` as `pathtrav`.

| Builtins | Read port |
|----------|-----------|
| `exif_imagetype`, `exif_read_data`, `exif_thumbnail` | `argument(0)` |
| `hash_file`, `hash_hmac_file`, `hash_update_file` | `argument(1)` |
| `md5_file`, `sha1_file` | `argument(0)` |
| `gzfile`, `gzopen`, `bzopen`, `readgzfile` | `argument(0)` |
| `mime_content_type`, `finfo::file` | `argument(0)` |
| `finfo_file` | `argument(1)` |
| `imagecreatefromavif`, `imagecreatefrombmp`, `imagecreatefromgd`, `imagecreatefromgd2`, `imagecreatefromgd2part`, `imagecreatefromgif`, `imagecreatefromjpeg`, `imagecreatefrompng`, `imagecreatefromtga`, `imagecreatefromwbmp`, `imagecreatefromwebp`, `imagecreatefromxbm`, `imagecreatefromxpm`, `imageloadfont` | `argument(0)` |
| `file_get_contents`, `fopen`, `file`, `copy` | `argument(0)` |
| `get_meta_tags`, `getimagesize`, `highlight_file`, `show_source`, `parse_ini_file`, `php_strip_whitespace` | `argument(0)` |
| `SplFileObject::__construct` | `argument(0)` |

The write destination of `copy` retains `file` on `argument(1)`; it gains no `ssrf`.
`readgzfile` retains its `html` sink. `imagecreatefromstring` consumes bytes rather
than a path and is outside this rule. `readfile` already carries both path sinks.

## Redirect Sink

`header` sends a redirect for a line whose name before the first colon is `Location`; PHP
compares that name with `strcasecmp`, which folds only the ASCII letters [@php-src]. The Condition matches `Location: /a`, `location: /a` and `LOCATION:/a`. It excludes `Location : /a` and `X-To: /a`. The `header`
entry therefore conditions `redirect` on the Caseless prefix `Location:` and restates psalm's
`header` point beside it. A target names another host only through a `//` or `scheme:` start,
so a sanitizer whose output alphabet holds neither `/` nor `:`, and URL encoding, which
encodes both, cover `redirect`; `base64_encode` does not, since its alphabet holds `/`.

## Validation Rules

- Without a Vocabulary Mapping, validation requires the generated taint Vocabulary as context. The local Vocabulary declares only the five additions in [Resource Layout](#resource-layout).
- Every entry omits the Signature and declares exactly one of the three taint Sections.
- No entry's section equals the taint set's section for the same subject
  and condition.
- A sinks entry whose subject the taint set also sinks contains every one
  of the taint set's sink points, with or without a condition.
- A consumer's mapping lists every psalm kind, `xpath`, `scheme`, `redirect`, `input`,
  `external`, and `path`; an unlisted name is the format library's `VocabularyException`.

## Maintenance

The set is edited by hand. A new sink is one entry with all of its kinds;
a subject the taint set already sinks copies psalm's points before adding
its own. A new kind or source kind is declared in `vocabulary.yaml` and enabled
in `policy.yaml` before any document names it.

## Exception / Error Types

Set loading raises the errors specified in [the resource design](design.md#exception--error-types).

## Open Gaps

- How can a sink Fact represent Scheme injection in the HTML output of `readgzfile` when argument 0 supplies a path and no argument identifies the URL position in the output?
- A `Location:` line whose constant text fixes the host, `header('Location: https://example.com/' . $_GET['p'])`, matches the same Caseless prefix as a line the request controls from its start, so `redirect` is reported where no other host can be reached; the condition states no target position.
- A redirect through another header line, `header('Refresh: 0; url=' . $_GET['u'])`, carries only the `header` point; no entry states `redirect` for it.
