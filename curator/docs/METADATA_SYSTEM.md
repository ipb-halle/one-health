# Metadata System

## Overview

The metadata system provides lookup data loaded from the database once at startup (phase 0 of the CLI pipeline). It describes *what can be stored*; the stored data itself lives in `elements`, `relations` and the typed value tables.

| Table | Java class | Purpose |
|---|---|---|
| `element_types` | `ElementType` | Kinds of elements: `NODE` types (ORGANISM, COMPOUND, DISEASE, SYNONYM, SOURCE) and `EDGE` types (TREATS, PRODUCES, HAS_SYNONYM, SOURCED_FROM) |
| `relation_types` | – | Allowed (left type, edge type, right type) triples |
| `field_definitions` | `FieldDefinition` | Properties of an element type, each with a `FieldType` |
| `dyn_enums` | `DynEnum` | Dynamic enumerations (label vocabularies) for fields of type `ENUM` |

Field definitions are addressed by id or by key `"<ELEMENT_TYPE>:<name>"` (e.g. `ORGANISM:synonym`).

## FieldType

`FieldType` (Java enum, matching the database type `field_type_enum`) maps a field to its value table and entity:

| FieldType | Table | Base type |
|---|---|---|
| `TEXT` | `text_fields` | TEXT |
| `INTEGER` | `integer_fields` | INTEGER |
| `ENUM` | `integer_fields` | INTEGER (value = `dyn_enums.id`) |
| `UUID` | `text_fields` | TEXT |
| `REAL` | `real_fields` | REAL |
| `COMPOUND` | `compound_fields` | COMPOUND (chemical structure as string) |

To add a field type: extend the database type, add an enum constant, and provide entity, repository, reader/writer and converter support in `de.ipb_halle.curator.fields`.

## Architecture

```
de.ipb_halle.curator/
├── MetadataLoader.java            ← CommandLineRunner (@Order(0)): loads metadata and mappings
└── metadata/
    ├── MetadataRepository.java    ← JdbcTemplate queries (element types, field definitions, dyn enums)
    ├── MetadataRegistry.java      ← holder and lookup for all metadata
    ├── ElementType.java
    ├── FieldDefinition.java / FieldDefinitionEntity.java
    ├── FieldType.java
    └── DynEnum.java
```

## Data Flow

1. `MetadataLoader.run()` reads via `MetadataRepository`.
2. The registry is initialised **in this order** (enforced by exceptions): `initializeElementTypes` → `initializeFieldDefinitions` → `initializeDynEnums`.
3. `SourceRegistry` is initialised afterwards and resolves its mappings against the `MetadataRegistry`.
4. Consumers `@Autowired` the registry.

## MetadataRegistry API

| Method | Returns | Notes |
|---|---|---|
| `getElementType(String id)` | `ElementType` | throws `IllegalArgumentException` if unknown |
| `findElementType(String id)` | `Optional<ElementType>` | |
| `getFieldDefinition(Integer id)` / `getFieldDefinition(String key)` | `FieldDefinition` | `null` if unknown |
| `getDynEnum(Integer fieldId, String label)` / `(Integer fieldId, Integer id)` | `DynEnum` | `null` for unknown label/id; throws if the field has no DynEnum |
| `getDynEnumsByFieldId(Integer fieldId)` | `Map<String, DynEnum>` (unmodifiable) | |
| `registerDynEnum(DynEnum)` | `DynEnum` | persists a new label at runtime (only for `ENUM` fields) |
| `isInitialized()` | `boolean` | |

## Design Decisions

- **JdbcTemplate, no JPA entities for lookup data** — read-mostly data, no session or dirty-checking overhead. (`FieldDefinitionEntity` is a plain row holder used during initialisation.)
- **Registry is the only mutable part** — `registerDynEnum` adds labels at runtime; the DynEnum maps are `ConcurrentHashMap`s.
- **Singleton scope** — all components are Spring singletons.
- Open points are tracked in `TODO.md`.
