/*
 * SPDX-License-Identifier: Apache-2.0
 * SPDX-FileCopyrightText: 2026 Leibniz-Institut f. Pflanzenbiochemie
 *
 * Curator
 * Curator provides an ETL pipeline to the One Health project.
 */
package de.ipb_halle.curator.source;

import de.ipb_halle.curator.metadata.ElementType;
import de.ipb_halle.curator.metadata.FieldDefinition;
import de.ipb_halle.curator.metadata.FieldType;
import de.ipb_halle.curator.metadata.MetadataRegistry;
import java.net.MalformedURLException;

import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * Singleton holder for all immutable metadata maps loaded from the database at startup.
 * Provides read-only access to element_types, field type groupings, and field definitions by name.
 * Order of initialization matters.
 */
@Component
public class SourceRegistry {

    @Autowired
    private MetadataRegistry metadataRegistry;

    private List<DataSource> dataSources;
    private Map<String, DataSource> dataSourcesById;

    private boolean dataSourcesInitialized = false;
    private boolean dataSourceParametersInitialized = false;
    private boolean elementMappingsInitialized = false;
    private boolean fieldMappingsInitialized = false;

    public void initializeDataSources(List<DataSourceEntity> dataSources) {
        if (dataSourcesInitialized) {
            throw new RuntimeException("Duplicate initialization of ElementTypes");
        }
        this.dataSources = dataSources.stream()
                .map(ds -> {
                    try {
                        return new DataSource(ds);
                    } catch(ClassNotFoundException | MalformedURLException ex) {
                        throw new RuntimeException("Misconfigured DataSource", ex);
                    }})
                .collect(Collectors.toList());

        this.dataSourcesById = this.dataSources.stream()
                .collect(Collectors.toMap(DataSource::getId, Function.identity()));
        dataSourcesInitialized = true;
    }

    public void initializeDataSourceParameters(List<DataSourceParameterEntity> dataSourceParameters) {
        if (! dataSourcesInitialized) {
            throw new RuntimeException("Missing initialization of DataSources");
        }
        if (dataSourceParametersInitialized) {
            throw new RuntimeException("Duplicate initialization of DataSourceParameters");
        }
        for (var dsp : dataSourceParameters) {
            DataSource ds = dataSourcesById.get(dsp.getId());
            if (ds == null) {
                throw new IllegalArgumentException("Unresolvable data source parameter.");
            }
            ds.addParameter(dsp);
        }
        dataSourceParametersInitialized = true;
    }

    public void initializeElementMappings(List<ElementMappingEntity> elementMappings) {
        if (! dataSourcesInitialized) {
            throw new RuntimeException("Missing initialization of DataSources");
        }
        if (elementMappingsInitialized) {
            throw new RuntimeException("Duplicate initialization of ElementMappings");
        }
        for( var em : elementMappings) {
            DataSource ds = dataSourcesById.get(em.getDataSourceId());
            ElementType et = metadataRegistry.findElementType(em.getElementTypeId()).orElse(null);
            FieldDefinition identityField = metadataRegistry.getFieldDefinition(em.getIdentityMapping());
            if ((ds == null) || (et == null) || (identityField == null)) {
                throw new IllegalArgumentException("Unresolvable element mapping.");
            }
            ElementMapping elementMapping = new ElementMapping(em, ds, et, identityField);
            ds.addElementMapping(elementMapping);
        }
        elementMappingsInitialized = true;
    }

    public void initializeFieldMappings(List<FieldMappingEntity> fieldMappings) {
        if (! dataSourcesInitialized) {
            throw new RuntimeException("Missing initialization of DataSources");
        }
        if (fieldMappingsInitialized) {
            throw new RuntimeException("Duplicate initialization of FieldMappings");
        }
        for (var fm : fieldMappings) {
            DataSource ds = dataSourcesById.get(fm.getDataSourceId());
            String[] mapping = fm.getMapping().split("=", 2);
            FieldDefinition field = metadataRegistry.getFieldDefinition(mapping[0]);
            String fixedValue = (mapping.length > 1) ? mapping[1] : null;
            if ((ds==null) || (field == null)
                    || ((fixedValue != null) && ! isDynEnumLabel(field, fixedValue))) {
                throw new IllegalArgumentException("Unresolvable field mapping.");
            }
            FieldMapping fieldMapping = new FieldMapping(fm, ds, field, fixedValue);
            ds.addFieldMapping(fieldMapping);
        }
        fieldMappingsInitialized = true;
    }

    /**
     * A mapping may fix the value of an ENUM field, written as {@code TYPE:field=LABEL}.
     */
    private boolean isDynEnumLabel(FieldDefinition field, String label) {
        return (field.getFieldType() == FieldType.ENUM)
                && (metadataRegistry.getDynEnum(field.getId(), label) != null);
    }

    public List<DataSource> getDataSources() {
        return dataSources;
    }

    public DataSource getDataSourceById(String id) {
        return dataSourcesById.get(id);
    }

    public boolean isInitialized() {
        return this.dataSourcesInitialized
                && this.dataSourceParametersInitialized
                && this.elementMappingsInitialized
                && this.fieldMappingsInitialized;
    }
}
