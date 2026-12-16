/*
 * SPDX-License-Identifier: Apache-2.0
 * SPDX-FileCopyrightText: 2026 Leibniz-Institut f. Pflanzenbiochemie
 *
 * Curator
 * Curator provides an ETL pipeline to the One Health project.
 */
package de.ipb_halle.curator.onehealth;

import de.ipb_halle.curator.fields.integer.DynEnumField;
import de.ipb_halle.curator.metadata.MetadataRegistry;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Finds the synonyms of an element. Synonyms are not shared between elements, so a
 * lookup is always relative to the parent element.
 */
@Service
public class SynonymService {

    static final String SYNONYM = "SYNONYM";
    static final String HAS_SYNONYM = "HAS_SYNONYM";

    @Autowired
    private RelationRepository relationRepository;

    @Autowired
    private ElementService elementService;

    @Autowired
    private MetadataRegistry registry;

    /**
     * Finds a synonym of the parent, which has the given name and is accepted by the matcher.
     *
     * @param incomingKind kind label of the synonym to be imported, see {@link SynonymMatcher}
     * @return the synonym element including its fields
     */
    @Transactional(readOnly = true)
    public Optional<Element> findSynonym(UUID parentId, String name, String incomingKind, SynonymMatcher matcher) {
        int valueFieldId = registry.getFieldDefinition(SYNONYM + ":value").getId();
        return relationRepository
                .findRightIdsByTextValueJPQL(parentId, HAS_SYNONYM, SYNONYM, valueFieldId, name)
                .stream()
                .map(id -> elementService.loadById(id).orElseThrow())
                .filter(synonym -> matcher.matches(getKind(synonym), incomingKind))
                .findFirst();
    }

    /**
     * @return the kind label of the synonym; the neutral kind if none is stored
     */
    public static String getKind(Element synonym) {
        return (synonym.getField("kind") instanceof DynEnumField kind)
                ? kind.getValue().getLabel()
                : SynonymMatcher.NEUTRAL_KIND;
    }
}
