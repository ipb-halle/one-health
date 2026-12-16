/*
 * SPDX-License-Identifier: Apache-2.0
 * SPDX-FileCopyrightText: 2026 Leibniz-Institut f. Pflanzenbiochemie
 *
 * Curator
 * Curator provides an ETL pipeline to the One Health project.
 */
package de.ipb_halle.curator.metadata;

import java.util.Collections;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import static java.util.stream.Collectors.toMap;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * Singleton holder for all immutable metadata maps loaded from the database at startup.
 * Provides read-only access to element_types, field type groupings, and field definitions by name.
 * Order of initialization matters.
 */
@Component
public class MetadataRegistry {

    @Autowired
    private MetadataRepository repository;

    private Map<Integer, Map<String, DynEnum>> dynEnumsByLabel;
    private Map<Integer, Map<Integer, DynEnum>> dynEnumsById;
    private Map<String, ElementType> elementTypesById;
    private Map<Integer, FieldDefinition> fieldDefinitionsById;
    private Map<String, FieldDefinition> fieldDefinitionsByKey;
    private Set<RelationType> relationTypes;
    private boolean dynEnumsInitialized = false;
    private boolean elementTypesInitialized = false;
    private boolean fieldDefinitionsInitialized = false;
    private boolean relationTypesInitialized = false;

    public void initializeDynEnums(List<DynEnum> dynEnums) {
        if (! fieldDefinitionsInitialized) {
            throw new RuntimeException("Missing initialization of FieldDefinitions");
        }
        if (dynEnumsInitialized) {
            throw new RuntimeException("Duplicate initialization of DynEnums");
        }
        dynEnumsByLabel = new ConcurrentHashMap<> ();
        dynEnumsById = new ConcurrentHashMap<> ();
        for (DynEnum d : dynEnums) {
            mapDynEnum(d);
        }
        dynEnumsInitialized = true;
    }

    private void mapDynEnum(DynEnum d) {
        Integer fieldId = d.getFieldDefinitionId();
        dynEnumsByLabel.computeIfAbsent(fieldId, k -> new ConcurrentHashMap<>())
                .put(normalizeLabel(d.getLabel()), d);
        dynEnumsById.computeIfAbsent(fieldId, k -> new ConcurrentHashMap<>())
                .put(d.getId(), d);
    }

    public void initializeElementTypes(List<ElementType> elementTypes) {
        if (elementTypesInitialized) {
            throw new RuntimeException("Duplicate initialization of ElementTypes");
        }
        elementTypesById = elementTypes.stream().collect(toMap(ElementType::getId, Function.identity()));
        elementTypesInitialized = true;
    }

    public void initializeFieldDefinitions(List<FieldDefinitionEntity> fieldDefEntities) {
        if (! (elementTypesInitialized)) {
            throw new RuntimeException("Missing initialization of ElementTypes");
        }
        if (fieldDefinitionsInitialized) {
            throw new RuntimeException("Duplicate initialization of FieldDefinitions");
        }
        List<FieldDefinition> fieldDefinitions = fieldDefEntities.stream()
                .map(fd -> registerFieldDefinition(fd))
                .toList();

        fieldDefinitionsById = fieldDefinitions.stream().collect(toMap(FieldDefinition::getId, Function.identity()));
        fieldDefinitionsByKey = fieldDefinitions.stream().collect(toMap(FieldDefinition::getKey, Function.identity()));
        fieldDefinitionsInitialized = true;
    }

    public void initializeRelationTypes(List<RelationType> relationTypeList) {
        if (! elementTypesInitialized) {
            throw new RuntimeException("Missing initialization of ElementTypes");
        }
        if (relationTypesInitialized) {
            throw new RuntimeException("Duplicate initialization of RelationTypes");
        }
        relationTypes = Set.copyOf(relationTypeList);
        relationTypesInitialized = true;
    }

    private FieldDefinition registerFieldDefinition(FieldDefinitionEntity fieldDefEntity) {
        ElementType elementType = getElementType(fieldDefEntity.getElementTypeId());
        FieldDefinition fieldDef = new FieldDefinition(fieldDefEntity,
                        elementType);
        elementType.getFieldDefinitions().add(fieldDef);
        return fieldDef;
    }

    /**
     * Labels are matched case-insensitively, with spaces and hyphens equal to underscores,
     * so that source terms like 'misspelling' or 'common-name' resolve to 'MISSPELLING' / 'COMMON_NAME'.
     */
    static String normalizeLabel(String label) {
        return label == null ? null : label.strip().replaceAll("[\\s-]+", "_").toUpperCase(java.util.Locale.ROOT);
    }

    public DynEnum getDynEnum(Integer fieldId, String label) {
        if (dynEnumsByLabel.containsKey(fieldId)) {
            return dynEnumsByLabel.get(fieldId).get(normalizeLabel(label));
        }
        throw new IllegalArgumentException("Field '%d' is not a DynEnum field".formatted(fieldId));
    }

    public DynEnum getDynEnum(Integer fieldId, Integer id) {
        if (dynEnumsById.containsKey(fieldId)) {
            return dynEnumsById.get(fieldId).get(id);
        }
        throw new IllegalArgumentException("Field '%d' is not a DynEnum field".formatted(fieldId));
    }

    public Map<String, DynEnum> getDynEnumsByFieldId(Integer fieldId) {
        if (dynEnumsById.containsKey(fieldId)) {
            return Collections.unmodifiableMap (dynEnumsByLabel.get(fieldId));
        }
        throw new IllegalArgumentException("DynEnum not defined for fieldId '%d'".formatted(fieldId));
    }

    public DynEnum registerDynEnum(DynEnum dynEnum) {
        if (fieldDefinitionsById.get(dynEnum.getFieldDefinitionId()).getFieldType() != FieldType.ENUM) {
            throw new IllegalArgumentException("Can't register DynEnum for non-DynEnum field '%d'"
                    .formatted(dynEnum.getFieldDefinitionId()));
        }
        synchronized (this) {
            try {
                DynEnum saved = repository.save(dynEnum);
                mapDynEnum(saved);
                return saved;
            } catch(Exception e) {
                throw new IllegalArgumentException("Registration of DynEnum failed.", e);
            }
        }
    }


    public ElementType getElementType(String id) {
        return findElementType(id).orElseThrow(
                () -> new IllegalArgumentException("Unknown ElementType '%s'".formatted(id)));
    }

    public Optional<ElementType> findElementType(String id) {
        return Optional.ofNullable(elementTypesById.get(id));
    }

    public FieldDefinition getFieldDefinition(Integer id) {
        return fieldDefinitionsById.get(id);
    }

    public FieldDefinition getFieldDefinition(String key) {
        return fieldDefinitionsByKey.get(key);
    }

    /**
     * Checks whether a relation triple of the given element types (left, EDGE, right)
     * is declared in {@code relation_types}.
     */
    public boolean isRelationAllowed(ElementType left, ElementType edge, ElementType right) {
        return relationTypes.contains(new RelationType(left.getId(), edge.getId(), right.getId()));
    }

    public boolean isInitialized() {
        return elementTypesInitialized && fieldDefinitionsInitialized && relationTypesInitialized;
    }
}
