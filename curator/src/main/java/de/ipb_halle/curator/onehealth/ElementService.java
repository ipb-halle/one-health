/*
 * SPDX-License-Identifier: Apache-2.0
 * SPDX-FileCopyrightText: 2026 Leibniz-Institut f. Pflanzenbiochemie
 *
 * Curator
 * Curator provides an ETL pipeline to the One Health project.
 */
package de.ipb_halle.curator.onehealth;

import de.ipb_halle.curator.fields.AbstractField;
import de.ipb_halle.curator.fields.FieldService;
import de.ipb_halle.curator.metadata.ElementType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 *
 * @author fblocal
 */
@Service
public class ElementService {

    private static final Logger logger = LoggerFactory.getLogger(ElementService.class);

    @Autowired
    private ElementConverter converter;

    @Autowired
    private ElementRepository repository;

    @Autowired
    private FieldService fieldService;

    @Transactional(readOnly = true)
    public List<Element> loadByType(ElementType type) {
       List<ElementEntity> elementEntities =  repository.findElementsByType(type.getId());
       List<Element> elements = converter.createDTOs(elementEntities);
       elements.stream().forEach(e -> e.addFields(fieldService.loadFields(e.getId())));
       return elements;
    }

    @Transactional(readOnly = true)
    public Optional<Element> loadByFieldValue(AbstractField queryField) {
        List <AbstractField> fields = fieldService.loadFieldsByValue(queryField, null, 0);
        if (fields.size() > 1) {
            logger.warn("Ambiguous lookup: {} fields match the query value; treating as not found",
                    fields.size());
        }
        if (fields.size() != 1) {
            return Optional.empty();
        }
        UUID elementId = fields.get(0).getId().getElementId();
        ElementEntity entity = repository.findElement(elementId)
                .orElseThrow(() -> new IllegalStateException(
                        "No Element found for field owner id " + elementId));
        Element element = converter.createDTO(entity);
        element.addFields(fieldService.loadFields(elementId));
        return Optional.of(element);
    }

    @Transactional(readOnly = true)
    public Optional<Element> loadById(UUID elementId) {
        return repository.findElement(elementId).map(entity -> {
            Element element = converter.createDTO(entity);
            element.addFields(fieldService.loadFields(elementId));
            return element;
        });
    }

    @Transactional
    public void save(Element element) {
        repository.save(element.createEntity());
        for(AbstractField field : element.getFields()) {
            fieldService.saveField(field);
        }
    }
}
