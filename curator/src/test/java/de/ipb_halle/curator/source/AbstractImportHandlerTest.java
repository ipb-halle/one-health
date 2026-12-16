/*
 * SPDX-License-Identifier: Apache-2.0
 * SPDX-FileCopyrightText: 2026 Leibniz-Institut f. Pflanzenbiochemie
 *
 * Curator
 * Curator provides an ETL pipeline to the One Health project.
 */
package de.ipb_halle.curator.source;

import de.ipb_halle.curator.metadata.ElementType;
import de.ipb_halle.curator.metadata.MetadataRegistry;
import de.ipb_halle.curator.onehealth.Element;
import de.ipb_halle.curator.onehealth.ElementService;
import de.ipb_halle.curator.onehealth.RelationDTO;
import de.ipb_halle.curator.onehealth.RelationService;
import java.util.Optional;
import static org.assertj.core.api.Assertions.assertThat;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AbstractImportHandlerTest {

    private static class Handler extends AbstractImportHandler {
        @Override
        public void importSource(DataSource source) {
        }

        void doSave() {
            save();
        }

        void doReset() {
            reset();
        }
    }

    private final ElementService elementService = mock(ElementService.class);
    private final RelationService relationService = mock(RelationService.class);
    private final MetadataRegistry registry = mock(MetadataRegistry.class);
    private final ElementType organismType = mock(ElementType.class);
    private final ElementType edgeType = mock(ElementType.class);
    private final ElementType synonymType = mock(ElementType.class);
    private Handler handler;

    @BeforeEach
    void setUp() {
        when(organismType.getId()).thenReturn("ORGANISM");
        when(edgeType.getId()).thenReturn("HAS_SYNONYM");
        when(synonymType.getId()).thenReturn("SYNONYM");
        ImportServices services = mock(ImportServices.class);
        when(services.getElementService()).thenReturn(elementService);
        when(services.getRelationService()).thenReturn(relationService);
        when(services.getMetadataRegistry()).thenReturn(registry);
        handler = new Handler();
        handler.setServices(services);
    }

    @Test
    void createRelation_allowed_savesElementsBeforeRelations() {
        when(registry.isRelationAllowed(organismType, edgeType, synonymType)).thenReturn(true);
        Element left = new Element(organismType);
        Element right = new Element(synonymType);
        handler.addElement(left);
        handler.addElement(right);
        when(relationService.findEdge(any(), any(), any())).thenReturn(Optional.empty());

        Optional<Element> edge = handler.createRelation(left, edgeType, right);

        assertThat(edge).isPresent();
        handler.doSave();
        InOrder order = inOrder(elementService, relationService);
        order.verify(elementService, times(3)).save(any(Element.class));
        order.verify(relationService).save(any(RelationDTO.class));
    }

    @Test
    void createRelation_notAllowed_returnsEmptyAndSavesNothing() {
        when(registry.isRelationAllowed(organismType, edgeType, synonymType)).thenReturn(false);

        Optional<Element> edge = handler.createRelation(
                new Element(organismType), edgeType, new Element(synonymType));

        assertThat(edge).isEmpty();
        handler.doSave();
        verify(relationService, never()).save(any(RelationDTO.class));
        verify(elementService, never()).save(any(Element.class));
    }

    @Test
    void createRelation_sameTripleTwice_returnsSameEdgeAndOneTriple() {
        when(registry.isRelationAllowed(organismType, edgeType, synonymType)).thenReturn(true);
        when(relationService.findEdge(any(), any(), any())).thenReturn(Optional.empty());
        Element left = new Element(organismType);
        Element right = new Element(synonymType);

        Element first = handler.createRelation(left, edgeType, right).orElseThrow();
        Element second = handler.createRelation(left, edgeType, right).orElseThrow();

        assertThat(second).isSameAs(first);
        handler.doSave();
        verify(relationService, times(1)).save(any(RelationDTO.class));
    }

    @Test
    void createRelation_tripleInDatabase_reusesStoredEdgeWithoutNewTriple() {
        when(registry.isRelationAllowed(organismType, edgeType, synonymType)).thenReturn(true);
        Element left = new Element(organismType);
        Element right = new Element(synonymType);
        Element stored = new Element(edgeType);
        when(relationService.findEdge(left.getId(), edgeType, right.getId()))
                .thenReturn(Optional.of(stored));

        Element edge = handler.createRelation(left, edgeType, right).orElseThrow();

        assertThat(edge).isSameAs(stored);
        handler.doSave();
        verify(relationService, never()).save(any(RelationDTO.class));
    }

    @Test
    void reset_clearsElementsAndRelations() {
        when(registry.isRelationAllowed(organismType, edgeType, synonymType)).thenReturn(true);
        when(relationService.findEdge(any(), any(), any())).thenReturn(Optional.empty());
        handler.createRelation(new Element(organismType), edgeType, new Element(synonymType));

        handler.doReset();
        handler.doSave();

        verify(elementService, never()).save(any(Element.class));
        verify(relationService, never()).save(any(RelationDTO.class));
    }
}
