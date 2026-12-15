# TODO / Open Decisions

Collected notes; resolved items move to the bottom. Roadmap lives in `future_direction.txt`.

## Open decisions
- [ ] **Soft delete (`is_obsolete`)**: AGENTS.md §10 is undecided; no column exists. Postponed.
- [ ] **Neo4j export**: programmatic (Spring Data Neo4j) vs. CSV/APOC. Undecided; keep Spring Data Neo4j dependencies.
- [ ] **Identifiers vs. `stableId`**: define how `stableId` relates to InChIKey / IRI (AGENTS.md §1).
- [ ] **Release versioning**: tagging of graph releases (`graph_version`); no step planned yet.
- [ ] **Package layout**: AGENTS.md §3 says package per data source; code is organised by feature.
- [ ] **Relation DTO**: `Relation` entity has no DTO; decide when writing `RelationService`.
- [ ] **`kind` on node vs. HAS_SYNONYM edge**: decide when data forces it.

## Technical debt / review notes
- [ ] `ElementService.loadByFieldValue`: needs a `(value, kind)`-aware lookup (step 3); ambiguous matches currently log WARN and return empty.
- [ ] Generic `RuntimeException`s in `MetadataRegistry`, `SourceRegistry`, writers, `FieldConverter` (~40 sites, 12 files); no custom exception hierarchy (§4).
- [ ] `MetadataRegistry`: init-order coupling (three ordered `initialize*` calls); `getFieldDefinition` still returns `null` for unknown ids (`SourceRegistry` relies on it).
- [ ] Step 2 limits: re-import creates new edge-element UUIDs (triples not idempotent); `RelationConverter.createDTO` is N+1; naming inconsistency `Element`(DTO)/`ElementEntity` vs. `Relation`(entity)/`RelationDTO`.
- [ ] `AbstractImportHandler`: holds mutable per-import state (revisit with step 2 design).
- [ ] `CuratorCliRunner`: manual `--run` parsing (use `ApplicationArguments`), 35 % coverage. (`run.sh` without `--run` is intended: imports are started manually.)
- [ ] `application.properties` contains datasource credentials; prod profile has no datasource URL.
- [ ] Coverage postponed (conceptual phase): packages `source.coconut` and `fields.compound` are below 80 %.
- [ ] Coverage gaps: `CoconutImportHandler` 0 %, `CompoundField` 0 %, `FieldMapping`/`ElementMapping` ~40 %, `ElementService` 72 %.
- [ ] Add a jacoco `check` rule for the 80 % goal (needs Docker/JDK run by owner).
- [ ] Migration scripts: edit `0001_onehealth.sql` / `9901_testdata.sql` in place (test DB only); `8000_data.sql` (production data) is touched later.

## Resolved
- Step 2: `RelationService`/`RelationDTO`/`RelationConverter`, relation types validated via `MetadataRegistry`, `ImportServices` replaces the per-service setters, `AbstractImportHandler.createRelation`. Build not run yet.
- `docs/METADATA_SYSTEM.md` rewritten and AGENTS.md §3 metadata example updated.
- `MetadataRegistry`: `getElementType` throws for unknown ids (`findElementType` returns `Optional`, used by `SourceRegistry`); DynEnum maps are `ConcurrentHashMap`. Build not run yet.
- `AbstractImportHandler`: `computeIfAbsent` + `createElement` reuses `addElement`; unused `NodeWriter` field removed from `CuratorCliRunner`. Build not run yet.
- Exception hierarchy (issue 4) postponed, see debt list.
- `ElementService.loadByFieldValue` returns `Optional<Element>` (callers and tests updated, new test for unknown value). Build not run yet.
- Dead Criteria code and the Criteria lookup removed from `ElementService` (now `repository.findElement`); `@Transactional` added per §4. Build not run yet.
- Redundant `findAll()` redeclarations removed from four repositories (were not derived queries; no violation). Build not run yet.
