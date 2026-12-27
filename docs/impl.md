# PHP Stubs — External APIs and developer instructions

## APIs

- **[commons-phpmodels]** `DocumentSetLoader.load(open, context, mapping)` preserves manifest order.
- **[commons-phpmodels]** `VocabularyMappingLoader.load(InputStream)` decodes the mapping used by both taint sets.
- **[commons-phpmodels]** `ModelEntry(subject, condition, signature, body)` represents one Model.
- **[commons-phpmodels]** `ArgPattern.matches(actual: List<IPrimitiveVal?>): Boolean?` returns null for an undecidable match.
- **[commons-phpmodels]** `ArgPattern` uses value equality for Condition keys.
- **[commons-phpmodels]** `ModelSubject.name` follows the [identity rules](https://github.com/jhu-seclab-cobra/commons-phpmodels/blob/d356ff45becb5983fc66ac544a00df6618ac224b/docs/model-declarations.md#subject-kinds) of its subject kind.
- **[commons-phpmodels]** `MethodSubject(owner, name)` folds ASCII case in both names.
- **[commons-phpmodels]** `ClassConstantSubject(owner, name)` folds ASCII case only in the owner.
- **[commons-phpmodels]** `SignatureInfo` retains declared unions in the [declaration types](https://github.com/jhu-seclab-cobra/commons-phpmodels/blob/d356ff45becb5983fc66ac544a00df6618ac224b/docs/design-declarations.md#signatureinfo-sealed).
- **[commons-phpmodels]** `DocumentSet.provenance?.verification` is null when the set omits provenance.
- **[commons-phpmodels]** `Precedence.DEFAULT.rank` assigns zero to `MANUAL` and one to `GENERATED`.
- **[commons-phpmodels]** `ModelBody.throws` distinguishes no assertion (null) from no exceptions within the [format boundary](https://github.com/jhu-seclab-cobra/commons-phpmodels/blob/d356ff45becb5983fc66ac544a00df6618ac224b/docs/model.md#relations) (empty set).
- **[commons-phpmodels]** `ModelBody.characters` supplies the optional character bound.
- **[commons-phpmodels]** `ModelBody.valueUnit()` at the catalog pin groups returns, propagation and characters.
- **[commons-phpmodels]** The standalone catalog pin lacks `ModelBody.callbacks`, `ModelBody.effects`, `Propagation.unchanged` and `SanitizerDecl.contexts` used by [record assembly](spec-merge.md#steps). It also lacks `ParameterInfo.writes` for [replacement counts](spec-extraction-signatures.md#steps), `ArgPattern.caselessPrefixes` for conditional sinks and `TokenizerDecl.contexts` for the bundled Vocabulary. The composite build substitutes a local commons-phpmodels checkout that defines these fields.
- **[commons-phpmodels]** `ArgumentCheck(argument, accepts, within, types)` ties a result test to an argument.
- **[commons-phpmodels]** `VocabularyMapping.apply` preserves an explicit type or character check when translation discards all its vulnerability names.
- **[commons-phpmodels]** `DocumentSetException.path` identifies the listed document that failed to load.
- **[commons-phpmodels]** `VocabularyException` reports an unmapped name.
- **[Kotlin]** `companion object : BuiltinLookup by bundled` delegates only interface members.
- **[Kotlin]** The top-level `bundled` initializer must avoid accessing the companion during construction.
- **[JDK]** `Class.getResourceAsStream(path)` returns null for a missing resource.
- **[SnakeYAML]** `Yaml(SafeConstructor(options)).compose(reader)` supplies nodes for catalog field validation.

## Libraries

- `com.github.jhu-seclab-cobra:commons-phpmodels:d356ff45becb5983fc66ac544a00df6618ac224b` — API dependency for Models, Signatures, Conditions and decoding; alias `cobra-commons-phpmodels` in `gradle/libs.versions.toml`.
- `org.yaml:snakeyaml:2.7` — implementation dependency for catalog decoding; alias `snakeyaml`.
- `com.github.jhu-seclab-cobra:commons-value` — transitive API dependency supplying Condition values; this module does not declare it directly.

## Developer instructions

- Gradle generates manifests for `models/`, `taint/`, `taint-rules/`, `value-rules/`, `models-test/`, selectable Library Set roots and the package directories of `library-rules/`.
- Exclude set-level vocabulary, policy, provenance and mapping files from model manifests.
- Edit manual rules, `models/language/` and `models/manual/` by hand.
- Regenerate generated documents through their producer.
- Run `TaintSetTest` for [generated taint validation](design-taint.md#validation-rules).
- Run `TaintRulesSetTest` for [manual taint validation](design-taint-rules.md#validation-rules).
- Run `ValueRulesSetTest` for [Value unit validation](design-value-rules.md#validation-rules).
- Run `python3 -B -m unittest discover -s tools -p "test_*.py"` for producer changes.
- Run the [four producers](design-extraction.md#caller-examples) in order on an isolated copy of the models.
- Repeat the sequence and check byte identity, including protected inputs and source hashes.
- Check every [handler source site](spec-extraction-handlers.md) after regeneration.
- Check strict decoding of the regenerated documents.
- Use `./gradlew build` to check the standalone catalog dependencies.
- Run composite model and stubs tests against substituted dependencies for extraction or decoding changes.
- Include the [named-extra and one-opcode tests](design-extraction-signatures.md#caller-examples).
- Run composite detekt tasks for extraction or decoding changes.
- Run `./gradlew test -Pperformance` to include tagged performance measurements.
- Run `python3 -I tools/import_library.py --upstreams <directory> --check` to compare regenerated library resources, notices and rejection data.

## Design-specific

### Source extraction

- [Signature extraction](spec-extraction-signatures.md) owns compiler body admission, native argument reception, scalar defaults, frameless/special arities and named-extra policies.
- [Handler design](design-extraction-handlers.md) owns shared C reading, lexical bindings, memory effects, continuation checkpoints and source-established call-context APIs.
- `models/language/keyword.yaml` owns `echo`, `empty`, `eval`, `isset`, `print` and `unset` outside generated extraction.
- `shell_exec` belongs to `standard`.

### Taint and Value units

- [Generated taint](design-taint.md) supplies Psalm’s kinds and input Policy.
- [Manual taint](design-taint-rules.md) supplies additional names and assertions.
- [Conditional Facts](concept-lookup.md#4-scenarios) describe the `filter_var` cases.
- [Receiver-triggered deserialization](concept-taint-rules.md#rationale-and-rejected-alternatives) falls outside argument-port sink data.
- Manual declarations cover `hebrevc`, `convert_cyr_string`, `money_format`, `each`, `mysql_query` and `create_function`.
- `create_function` omits propagation because the format cannot express an empty propagation set.
- [Value rules](design-value-rules.md) specify layout and subject checks.
- [Resource design](design.md#resource-layout) specifies PHP extension derivation and platform-dependent constants.
