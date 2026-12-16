/*
 * SPDX-License-Identifier: Apache-2.0
 * SPDX-FileCopyrightText: 2026 Leibniz-Institut f. Pflanzenbiochemie
 *
 * Curator
 * Curator provides an ETL pipeline to the One Health project.
 */
package de.ipb_halle.curator.source;

import de.ipb_halle.curator.fields.AbstractField;
import de.ipb_halle.curator.fields.FieldConverter;
import de.ipb_halle.curator.fields.FieldService;
import de.ipb_halle.curator.fields.text.TextField;
import de.ipb_halle.curator.metadata.ElementType;
import de.ipb_halle.curator.metadata.FieldDefinition;
import de.ipb_halle.curator.metadata.MetadataRegistry;
import de.ipb_halle.curator.onehealth.Element;
import de.ipb_halle.curator.onehealth.ElementService;
import de.ipb_halle.curator.onehealth.RelationDTO;
import de.ipb_halle.curator.onehealth.RelationService;
import de.ipb_halle.curator.onehealth.SynonymMatcher;
import de.ipb_halle.curator.onehealth.SynonymService;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 *
 * @author fblocal
 */
public abstract class AbstractImportHandler implements ImportHandler {

    /** Data source parameter: name of a {@code SynonymMatch}; default is {@code NAME_ONLY}. */
    public static final String PARAMETER_SYNONYM_MATCH = "SYNONYM_MATCH";
    /** Data source parameter: comma separated synonym kinds, which are not matched in mode {@code EXCLUDING}. */
    public static final String PARAMETER_SYNONYM_EXCLUDE_KINDS = "SYNONYM_EXCLUDE_KINDS";

    private static final Logger logger = LoggerFactory.getLogger(AbstractImportHandler.class);

    protected ElementService elementService;
    protected RelationService relationService;
    protected SynonymService synonymService;
    protected FieldService fieldService;
    protected MetadataRegistry registry;
    protected FieldConverter converter;

    protected Map<String, List<Element>> elementDTOsByType = new HashMap<> ();
    private final List<RelationDTO> relationDTOs = new ArrayList<> ();
    private final Map<String, Element> edgesByKey = new HashMap<> ();
    private final Map<UUID, List<Element>> synonymsByParentId = new HashMap<> ();

    @Override
    public ImportHandler setServices(ImportServices services) {
        this.elementService = services.getElementService();
        this.relationService = services.getRelationService();
        this.synonymService = services.getSynonymService();
        this.fieldService = services.getFieldService();
        this.registry = services.getMetadataRegistry();
        this.converter = services.getFieldConverter();
        return this;
    }

    protected Element createElement(ElementType elementType, FieldDefinition fieldDefinition, String value) {
        Element elementDTO = new Element(elementType);
        AbstractField field = createField(elementDTO.getId(), fieldDefinition, value);
        elementDTO.addField(field);
        addElement(elementDTO);
        return elementDTO;
    }

    protected AbstractField createField(UUID elementId, FieldDefinition fieldDefinition, String value) {
        return converter.fromString(elementId, fieldDefinition, value);
    }

    protected void addElement(Element elementDTO) {
        elementDTOsByType
                .computeIfAbsent(elementDTO.getType().getId(), id -> new ArrayList<>())
                .add(elementDTO);
    }

    /**
     * Creates an edge element of the given type and registers the triple
     * {@code left -edge-> right}; both are saved with {@link #save()}. Fields (e.g. a
     * confidence) can be added to the returned edge element before saving.
     * <p>
     * Idempotent: if the same triple (left, edge type, right) was already created in this
     * import or exists in the database, the existing edge element is returned and no new
     * triple is registered.
     *
     * @return the edge element, or empty (after logging a warning) if the element
     *         types are not an allowed combination in {@code relation_types}
     */
    protected Optional<Element> createRelation(Element left, ElementType edgeType, Element right) {
        if (! registry.isRelationAllowed(left.getType(), edgeType, right.getType())) {
            logger.warn("Relation {} -{}-> {} is not defined in relation_types; skipped",
                    left.getType().getId(), edgeType.getId(), right.getType().getId());
            return Optional.empty();
        }
        String key = left.getId() + "|" + edgeType.getId() + "|" + right.getId();
        Element known = edgesByKey.get(key);
        if (known != null) {
            return Optional.of(known);
        }
        Optional<Element> stored = relationService.findEdge(left.getId(), edgeType, right.getId());
        if (stored.isPresent()) {
            edgesByKey.put(key, stored.get());
            addElement(stored.get());
            return stored;
        }
        Element edge = new Element(edgeType);
        edgesByKey.put(key, edge);
        addElement(edge);
        relationDTOs.add(new RelationDTO(left, edge, right));
        return Optional.of(edge);
    }

    protected SynonymMatcher createSynonymMatcher(DataSource dataSource) {
        Object mode = dataSource.getParameter(PARAMETER_SYNONYM_MATCH);
        Object excluded = dataSource.getParameter(PARAMETER_SYNONYM_EXCLUDE_KINDS);
        return SynonymMatcher.fromParameters(
                (mode == null) ? null : mode.toString(),
                (excluded == null) ? null : excluded.toString());
    }

    /**
     * Adds a synonym to the parent element. An existing synonym of the parent (in this import
     * or in the database), which has the same name and is accepted by the matcher, is reused;
     * if it has only the neutral kind and a specific kind is given, its kind is updated.
     * Otherwise a new SYNONYM element and a HAS_SYNONYM relation are created.
     *
     * @param kind kind label, {@link SynonymMatcher#NEUTRAL_KIND} if the source states none
     * @return the new or existing synonym element
     */
    protected Element addSynonym(Element parent, String name, String kind, SynonymMatcher matcher) {
        Optional<Element> existing = findPendingSynonym(parent, name, kind, matcher)
                .or(() -> synonymService.findSynonym(parent.getId(), name, kind, matcher));
        if (existing.isPresent()) {
            updateNeutralKind(existing.get(), kind);
            return existing.get();
        }
        Element synonym = createElement(registry.getElementType("SYNONYM"),
                registry.getFieldDefinition("SYNONYM:value"), name);
        synonym.addField(createField(synonym.getId(), registry.getFieldDefinition("SYNONYM:kind"), kind));
        createRelation(parent, registry.getElementType("HAS_SYNONYM"), synonym);
        synonymsByParentId.computeIfAbsent(parent.getId(), id -> new ArrayList<>()).add(synonym);
        return synonym;
    }

    private Optional<Element> findPendingSynonym(Element parent, String name, String kind, SynonymMatcher matcher) {
        return synonymsByParentId.getOrDefault(parent.getId(), List.of()).stream()
                .filter(s -> name.equals(((TextField) s.getField("value")).getValue()))
                .filter(s -> matcher.matches(SynonymService.getKind(s), kind))
                .findFirst();
    }

    private void updateNeutralKind(Element synonym, String kind) {
        if (SynonymMatcher.NEUTRAL_KIND.equals(SynonymService.getKind(synonym))
                && ! SynonymMatcher.NEUTRAL_KIND.equals(kind)) {
            synonym.setField(createField(synonym.getId(), registry.getFieldDefinition("SYNONYM:kind"), kind));
            if (! elementDTOsByType.getOrDefault("SYNONYM", List.of()).contains(synonym)) {
                addElement(synonym);
            }
        }
    }

    protected void reset() {
        this.synonymsByParentId.clear();
        this.elementDTOsByType.clear();
        this.relationDTOs.clear();
        this.edgesByKey.clear();
    }

    /**
     * Saves all elements first, then the relations (foreign keys).
     */
    protected void save() {
        for (List<Element> elements : elementDTOsByType.values()) {
            for (Element element : elements) {
                elementService.save(element);
            }
        }
        for (RelationDTO relation : relationDTOs) {
            relationService.save(relation);
        }
    }
}
