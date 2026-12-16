/*
 * SPDX-License-Identifier: Apache-2.0
 * SPDX-FileCopyrightText: 2026 Leibniz-Institut f. Pflanzenbiochemie
 *
 * Curator
 * Curator provides an ETL pipeline to the One Health project.
 */
package de.ipb_halle.curator.source;

import de.ipb_halle.curator.fields.FieldConverter;
import de.ipb_halle.curator.fields.FieldService;
import de.ipb_halle.curator.metadata.MetadataRegistry;
import de.ipb_halle.curator.onehealth.ElementService;
import de.ipb_halle.curator.onehealth.RelationService;
import de.ipb_halle.curator.onehealth.SynonymService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * The collaborators an {@link ImportHandler} needs. Handlers are not Spring beans;
 * they receive this holder from the {@link ImportHandlerFactory}, so that adding a
 * service does not change the {@link ImportHandler} interface.
 */
@Component
public class ImportServices {

    @Autowired
    private ElementService elementService;

    @Autowired
    private RelationService relationService;

    @Autowired
    private SynonymService synonymService;

    @Autowired
    private FieldConverter fieldConverter;

    @Autowired
    private FieldService fieldService;

    @Autowired
    private MetadataRegistry metadataRegistry;

    public ElementService getElementService() {
        return elementService;
    }

    public RelationService getRelationService() {
        return relationService;
    }

    public SynonymService getSynonymService() {
        return synonymService;
    }

    public FieldConverter getFieldConverter() {
        return fieldConverter;
    }

    public FieldService getFieldService() {
        return fieldService;
    }

    public MetadataRegistry getMetadataRegistry() {
        return metadataRegistry;
    }
}
