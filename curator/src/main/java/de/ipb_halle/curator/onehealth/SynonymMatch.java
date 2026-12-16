/*
 * SPDX-License-Identifier: Apache-2.0
 * SPDX-FileCopyrightText: 2026 Leibniz-Institut f. Pflanzenbiochemie
 *
 * Curator
 * Curator provides an ETL pipeline to the One Health project.
 */
package de.ipb_halle.curator.onehealth;

/**
 * How an existing synonym of an element is matched against an incoming one.
 * The name must always be equal; the modes differ in the treatment of the kind.
 */
public enum SynonymMatch {
    /** The kind must be equal, too. */
    STRICT,
    /** The kind is ignored. */
    NAME_ONLY,
    /** Existing synonyms of an excluded kind (e.g. misnomer) do not match. */
    EXCLUDING
}
