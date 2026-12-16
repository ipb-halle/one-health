# Design Decisions & Roadmap

Distilled from the earlier design sessions. Open questions and technical debt live in `TODO.md`,
project guidelines in `AGENTS.md`, the metadata system in `docs/METADATA_SYSTEM.md`.

## Architecture in one paragraph

PostgreSQL is the source of truth; Neo4j is a derived, rebuildable query view (full rebuild per
release, no incremental sync). Traversal, neighbourhood and ontology-subtree queries belong to Neo4j;
per-source detail, full-text and structure search stay in PostgreSQL. Node-level provenance and
the export mechanism are described below.

## Relational model

- `elements` is a pure identity table (`id`, `type_id`). All node content lives in typed value
  tables (`text_fields`, `integer_fields`, `real_fields`, `compound_fields`) keyed by
  `(element_id, field_id)`. Meaning is recovered via `element_types` + `field_definitions`.
- Edges are elements too (`element_class = 'EDGE'`); a triple in `relations` is
  `(left_id, relation_id = edge element, right_id)`. Edges can carry fields.
- New attributes, node kinds and vocabularies are **data** (seed rows, `dyn_enums`), not DDL.
- `data_sources` = ETL provenance (e.g. COCONUT). `SOURCE` elements = content provenance
  (paper, book, database). Keep both concepts separate.
- `text_fields` deliberately mixes node values and properties; this is what enables one general
  full-text index. Do not split value tables per node type.

## Synonyms

- Synonyms are `SYNONYM` nodes linked by a `HAS_SYNONYM` edge, not multivalued fields.
- `SYNONYM.value` (TEXT, mandatory), `SYNONYM.kind` (ENUM via `dyn_enums`), `SYNONYM.stableId` (TEXT).
- One TEXT field per synonym kind was rejected (no "exactly one" constraint, N-1 NULL export
  columns, code change per new kind).
- Decision (owner, 2026-12-16): exact modeling of each single synonym over query performance.
  A `SYNONYM` node belongs to exactly one parent; there is **no global deduplication by value**.
  Names shared by several entities (e.g. heterotypic synonyms) appear as several nodes with the
  same `value` and are found via a text query on `value`, not via a shared node.
- `kind` stays on the node and is optional: many sources deliver synonyms without a kind, which
  are stored with the neutral kind `SYNONYM`. Kinds that matter for curation (misnomer,
  misspelling, heterotypic) are set when the source states them.
- Idempotent re-import: a synonym is identified within its parent by name and kind, looked up
  via the parent's `HAS_SYNONYM` edges (`SynonymService.findSynonym`). Existing synonyms of the
  parent are matched in one of three modes (`SynonymMatch`): `STRICT` (name and kind), `NAME_ONLY`
  (kind ignored), `EXCLUDING` (name; existing synonyms of an excluded kind such as misnomer or
  misspelling do not match). A name with two kinds under one parent yields two nodes.
- Import order: if a matched synonym has only the neutral kind and a later source states a
  specific kind, the kind of the existing node is updated.
- The match mode is a data source parameter (`SYNONYM_MATCH`, default `NAME_ONLY`; for
  `EXCLUDING` also `SYNONYM_EXCLUDE_KINDS`, comma separated). One mode per data source.
- Mapping syntax: `field_mappings.mapping = 'SYNONYM:kind=MISNOMER'` fixes the kind of every
  synonym read from that source field; `'SYNONYM:value'` means "no kind stated" (neutral kind).
- YAGNI decision: per-mapping parameters (the commented-out `element_mapping_parameters` /
  `field_mapping_parameters` tables in `0001_onehealth.sql`) are not implemented; neither entities
  nor logic exist. Revisit when a single data source needs different modes per field.

### Organism identity and parent type (decided, not yet implemented)
- Organisms from sources without a primary name (COCONUT) are found via synonyms, optionally excluding kinds (e.g. misnomer, misspelling) with `SynonymMatch.EXCLUDING`. The `primary name` field is a bootstrap device and will be dropped.
- Names differ between sources (authority suffixes), so name normalisation rules are expected; a heterotypic name may belong to several organisms, so lookups may be ambiguous (WARN and skip, no exception).
- No match: a new ORGANISM with a synonym is created. This needs a global `SynonymService.findParents(name, parentType, matcher)`.
- Mapping syntax for the parent type of a synonym: `SYNONYM:value@COMPOUND`, `SYNONYM:value@ORGANISM`.
- DynEnum labels are matched case-insensitively, spaces/hyphens as underscores; source PURLs are translated to labels in `field_mappings`.
- No production database exists yet: seed ids may change; tests resolve ids through `MetadataRegistry`.

## Provenance

`SOURCE` node (intrinsic reliability) + `SOURCED_FROM` edge (per-claim confidence, date) + a
`relations` triple. Works for node and edge elements, supports one claim with N sources of varying
trust. Edge properties exported to Neo4j are aggregates; fine-grained attribution stays in PostgreSQL.

## Relations are idempotent

The natural key of a relation is `(left, edge type, right)`. Re-creating a triple returns the
existing edge element and creates no second edge or triple
(`AbstractImportHandler.createRelation`, `RelationService.findEdge`).

## Neo4j target model (guidance)

- Super-label `:Entity` plus specific labels; ontologies (`:Taxon`, `:CompoundClass`,
  `:DiseaseClass`) as own labels with `IS_A` edges; `:Synonym` and `:Source` as nodes.
- No reification of edges by default (edge properties are cheaper for traversal-heavy, static
  graphs); reify only if per-source graph-side queries are needed.
- Index `id`, `stableId`, `Synonym.value`. Tag nodes/edges with a release version.
- Diseases will later become targets/activities: carry a `:Target` label on diseases now.
- Measurements (logP/pKa, experimental vs. predicted): canonical value as REAL field plus method
  ENUM; introduce a `MEASUREMENT` node type only if several coexisting values are needed.

## Step plan

| # | Step | State |
|---|------|-------|
| 1 | Seed data: SYNONYM, SOURCE, HAS_SYNONYM, SOURCED_FROM, relation types, enums (`9901_testdata.sql`) | done |
| 2 | `RelationService`, `RelationDTO`, `RelationConverter`, `AbstractImportHandler.createRelation` | done |
| 2a | Idempotent relation creation | done (build pending) |
| 3 | Repoint mappings and handlers to SYNONYM elements. OWL import and lookup done; COCONUT handler, `@PARENT` syntax, retiring `primary name`/`synonym` fields open (see `TODO.md`) | in progress |
| 4 | General-search view `text_content` (`text_fields` ⨝ `elements` ⨝ `field_definitions`), additive DDL | open |
| 5 | Export: `RelationWriter` carries edge fields by joining the edge element to its field tables | open |
| 6 | Tests: triple saves, synonym matching per parent, per-source confidence | with each step |
| 7 | Mirror seed additions into `8000_data.sql` (production data) | after review |
