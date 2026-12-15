/*
 * SPDX-License-Identifier: Apache-2.0
 * SPDX-FileCopyrightText: 2026 Leibniz-Institut f. Pflanzenbiochemie
 *
 * Curator
 * Curator provides an ETL pipeline to the One Health project.
 */
package de.ipb_halle.curator.onehealth;

import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * Converts between {@link Relation} entities and {@link RelationDTO}s.
 */
@Component
public class RelationConverter {

    @Autowired
    private ElementRepository elementRepository;

    @Autowired
    private ElementConverter elementConverter;

    public Relation createEntity(RelationDTO relation) {
        return new Relation(
                relation.getLeft().getId(),
                relation.getEdge().getId(),
                relation.getRight().getId());
    }

    /**
     * Creates a DTO whose elements carry id and type, but no fields.
     */
    public RelationDTO createDTO(Relation relation) {
        RelationId id = relation.getId();
        return new RelationDTO(
                loadElement(id.getLeftId()),
                loadElement(id.getRelationId()),
                loadElement(id.getRightId()));
    }

    private Element loadElement(UUID elementId) {
        ElementEntity entity = elementRepository.findElement(elementId)
                .orElseThrow(() -> new IllegalStateException("No Element found for id " + elementId));
        return elementConverter.createDTO(entity);
    }
}
