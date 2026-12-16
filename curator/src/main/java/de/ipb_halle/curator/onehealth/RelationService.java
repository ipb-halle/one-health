/*
 * SPDX-License-Identifier: Apache-2.0
 * SPDX-FileCopyrightText: 2026 Leibniz-Institut f. Pflanzenbiochemie
 *
 * Curator
 * Curator provides an ETL pipeline to the One Health project.
 */
package de.ipb_halle.curator.onehealth;

import de.ipb_halle.curator.metadata.ElementType;
import de.ipb_halle.curator.metadata.MetadataRegistry;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Persists and loads relation triples. All three elements of a triple must have
 * been saved before the triple itself is saved (foreign keys).
 */
@Service
public class RelationService {

    private static final Logger logger = LoggerFactory.getLogger(RelationService.class);

    @Autowired
    private RelationRepository repository;

    @Autowired
    private RelationConverter converter;

    @Autowired
    private ElementConverter elementConverter;

    @Autowired
    private MetadataRegistry registry;

    /**
     * Saves the relation if its element types form an allowed combination
     * according to {@code relation_types}.
     *
     * @return the relation, or empty (after logging a warning) if the combination is not allowed
     */
    @Transactional
    public Optional<RelationDTO> save(RelationDTO relation) {
        if (! registry.isRelationAllowed(relation.getLeft().getType(),
                relation.getEdge().getType(), relation.getRight().getType())) {
            logger.warn("Relation {} -{}-> {} is not defined in relation_types; skipped",
                    relation.getLeft().getType().getId(),
                    relation.getEdge().getType().getId(),
                    relation.getRight().getType().getId());
            return Optional.empty();
        }
        repository.save(converter.createEntity(relation));
        return Optional.of(relation);
    }

    /**
     * Loads all relations having the given element on the left side.
     * The elements of the returned relations carry no fields.
     */
    @Transactional(readOnly = true)
    public List<RelationDTO> loadByLeftId(UUID leftId) {
        return repository.findRelationsByLeftId(leftId).stream()
                .map(converter::createDTO)
                .toList();
    }

    /**
     * Looks up the edge element of the given type connecting two elements. This is the
     * natural key of a relation and makes relation creation idempotent. The returned
     * element carries no fields.
     */
    @Transactional(readOnly = true)
    public Optional<Element> findEdge(UUID leftId, ElementType edgeType, UUID rightId) {
        List<ElementEntity> edges = repository.findEdgesJPQL(leftId, edgeType.getId(), rightId);
        if (edges.size() > 1) {
            logger.warn("{} edges of type {} exist between {} and {}; using the first",
                    edges.size(), edgeType.getId(), leftId, rightId);
        }
        return edges.stream().findFirst().map(elementConverter::createDTO);
    }
}
