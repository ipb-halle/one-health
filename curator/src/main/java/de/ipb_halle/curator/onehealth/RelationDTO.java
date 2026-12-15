/*
 * SPDX-License-Identifier: Apache-2.0
 * SPDX-FileCopyrightText: 2026 Leibniz-Institut f. Pflanzenbiochemie
 *
 * Curator
 * Curator provides an ETL pipeline to the One Health project.
 */
package de.ipb_halle.curator.onehealth;

import java.util.Objects;

/**
 * A relation triple: {@code left} -{@code edge}-&gt; {@code right}. The edge is an
 * element of an EDGE element type and may carry fields of its own (e.g. a confidence).
 * Elements read via {@link RelationService} are loaded without their fields.
 */
public final class RelationDTO {

    private final Element left;
    private final Element edge;
    private final Element right;

    public RelationDTO(Element left, Element edge, Element right) {
        this.left = Objects.requireNonNull(left);
        this.edge = Objects.requireNonNull(edge);
        this.right = Objects.requireNonNull(right);
    }

    public Element getLeft() {
        return left;
    }

    public Element getEdge() {
        return edge;
    }

    public Element getRight() {
        return right;
    }
}
