/*
 * SPDX-License-Identifier: Apache-2.0
 * SPDX-FileCopyrightText: 2026 Leibniz-Institut f. Pflanzenbiochemie
 *
 * Curator
 * Curator provides an ETL pipeline to the One Health project.
 */
package de.ipb_halle.curator.onehealth;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

/**
 *
 * @author fblocal
 */
@Repository
public interface RelationRepository extends JpaRepository<Relation, RelationId>, JpaSpecificationExecutor<Relation> {

    /**
     * Fetch a single TextField by its id using JPQL.
     */
    @Query("SELECT r FROM Relation r WHERE r.id.leftId = :left AND r.id.relationId = :relation AND r.id.rightId = :right")
    Optional<Relation> findElement(UUID left, UUID relation, UUID right);

    @Query("SELECT r FROM Relation r WHERE r.id.leftId = :leftId")
    List<Relation> findRelationsByLeftId(UUID leftId);

    @Query("SELECT e FROM ElementEntity e, Relation r WHERE r.id.relationId = e.id "
            + "AND r.id.leftId = :leftId AND r.id.rightId = :rightId AND e.typeId = :edgeTypeId")
    List<ElementEntity> findEdgesJPQL(UUID leftId, String edgeTypeId, UUID rightId);

    /**
     * Ids of the right-hand elements of type {@code rightTypeId}, which are connected to {@code leftId}
     * via an edge of type {@code edgeTypeId} and carry the given text value in the given field.
     */
    @Query("SELECT r.id.rightId FROM Relation r, ElementEntity edge, ElementEntity target, TextFieldEntity t "
            + "WHERE r.id.leftId = :leftId AND edge.id = r.id.relationId AND edge.typeId = :edgeTypeId "
            + "AND target.id = r.id.rightId AND target.typeId = :rightTypeId "
            + "AND t.id.elementId = target.id AND t.id.fieldId = :fieldId AND t.value = :value")
    List<UUID> findRightIdsByTextValueJPQL(UUID leftId, String edgeTypeId, String rightTypeId, int fieldId, String value);
}
