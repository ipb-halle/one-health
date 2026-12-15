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
import de.ipb_halle.curator.metadata.ElementType;
import de.ipb_halle.curator.metadata.FieldDefinition;
import de.ipb_halle.curator.metadata.MetadataRegistry;
import de.ipb_halle.curator.onehealth.Element;
import de.ipb_halle.curator.onehealth.ElementService;
import de.ipb_halle.curator.onehealth.RelationDTO;
import de.ipb_halle.curator.onehealth.RelationService;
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

    private static final Logger logger = LoggerFactory.getLogger(AbstractImportHandler.class);

    protected ElementService elementService;
    protected RelationService relationService;
    protected FieldService fieldService;
    protected MetadataRegistry registry;
    protected FieldConverter converter;

    protected Map<String, List<Element>> elementDTOsByType = new HashMap<> ();
    private final List<RelationDTO> relationDTOs = new ArrayList<> ();

    @Override
    public ImportHandler setServices(ImportServices services) {
        this.elementService = services.getElementService();
        this.relationService = services.getRelationService();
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
        Element edge = new Element(edgeType);
        addElement(edge);
        relationDTOs.add(new RelationDTO(left, edge, right));
        return Optional.of(edge);
    }

    protected void reset() {
        this.elementDTOsByType.clear();
        this.relationDTOs.clear();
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
