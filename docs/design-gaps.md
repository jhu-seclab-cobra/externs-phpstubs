[Owning design](design.md).

# Resource coverage gaps

- Which producer or declaration error explains these constant differences? `E_ALL`, `T_ABSTRACT`, `T_STRING`, `T_VARIABLE`, `T_LNUMBER`, `T_DNUMBER`,
  `FILTER_VALIDATE_MAC` and `OPENSSL_ALGO_MD5` are declared with values that
  differ from PHP 8.5.12 (`E_ALL` 32767 against 30719, `FILTER_VALIDATE_MAC`
  281 against 276, `OPENSSL_ALGO_MD5` 4 against 2); the cause (PHP version or
  declaration error) is not established.
- How should the constant producer cover the missing extension declarations? The reported comparison found declarations for 242 of the 3025 global constants defined by PHP 8.5.12. Reproducing that intersection requires the PHP build configuration and enabled extension list, both missing from the comparison. Missing examples include `FILEINFO_*`, `LIBXML_*` and `SOAP_*` constants, and in the filter extension `FILTER_SANITIZE_FULL_SPECIAL_CHARS`, `FILTER_REQUIRE_ARRAY` and `FILTER_FLAG_ALLOW_HEX`. The models declare `CURLOPT_URL`, `SEEK_SET` and `LOCK_EX`. A call
  with an undeclared constant as an argument is reported by no sink, so `new finfo(FILEINFO_NONE, $_GET['m'])` and
  `new SimpleXMLElement($_GET['u'], LIBXML_NOENT, true)` report nothing while the same calls with the literal flag
  report their constructor sink. PHP throws an error at a constant that is not defined, so the analysis reads no statement
  after such a call either: `filter_var($_GET['x'], FILTER_SANITIZE_FULL_SPECIAL_CHARS); echo $_GET['x'];` reports nothing.
- **Sanitizer facts without the condition their result depends on.** Facts of three functions cover results that
  PHP returns unsafe, so their Findings are missed. The `html` facts of `filter_var`, and the `scheme` facts of its two
  number filters, hold for every `options`, although an `options` array can name a `default` that a failed validation
  returns unchanged, and `FILTER_REQUIRE_ARRAY` returns an array with the keys of the argument. The fact of `strip_tags`
  holds with an allowed tag too, whose attributes stay: `strip_tags($_GET['x'], '<b>')` keeps an event handler. The `sql`
  fact of `addslashes` holds outside quote signs, where a value changes the query with no character that the function
  escapes.
- Which URL arguments cause a request and require an `ssrf` sink Fact? On PHP 8.5.12, `Dom\XMLDocument::createFromFile`,
  `Dom\Document::schemaValidate` and `Dom\Document::relaxNgValidate` send requests but lack that Fact.
  Independent confirmation requires a declaration or implementation identifying the URL argument.
  For `yaml_parse_file`, `yaml_parse_url`, `ldap_connect`, the `http_*` and `swoole` request functions and other builtins
  with a `filename`, `uri` or `url` parameter, which arguments trigger an observable request to the supplied address?
- Should declarations absent from the target PHP release be removed? `PHP_FLOAT_INF`, `PHP_FLOAT_NAN`, `ARRAY_UNIQUE_REGULAR` and the
  `PDO_FETCH_*` constants are declared, but PHP 8.5.12 defines none of them.
- How can constant regeneration preserve the manual declaration exclusion? The four php-src tools write no global constant entries, and `tools/convert_stubs.py`, named by `models/provenance.yaml`, is absent. The producer has no available exclusion mechanism for the subjects declared in `manual/core.yaml`; duplicate detection and `ManualDeclarationsTest` are the checks that detect overlap.
