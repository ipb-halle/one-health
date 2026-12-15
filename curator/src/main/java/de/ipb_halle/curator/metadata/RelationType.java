/*
 * SPDX-License-Identifier: Apache-2.0
 * SPDX-FileCopyrightText: 2026 Leibniz-Institut f. Pflanzenbiochemie
 *
 * Curator
 * Curator provides an ETL pipeline to the One Health project.
 */
package de.ipb_halle.curator.metadata;

/**
 * An allowed combination of element types in a relation triple, derived from a
 * {@code relation_types} row. The middle type is the EDGE element type.
 */
public record RelationType(String leftTypeId, String relationTypeId, String rightTypeId) {
}
