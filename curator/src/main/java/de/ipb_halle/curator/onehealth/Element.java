/*
 * SPDX-License-Identifier: Apache-2.0
 * SPDX-FileCopyrightText: 2026 Leibniz-Institut f. Pflanzenbiochemie
 *
 * Curator
 * Curator provides an ETL pipeline to the One Health project.
 */
package de.ipb_halle.curator.onehealth;

import de.ipb_halle.curator.metadata.ElementType;
import java.util.Collection;
import java.util.UUID;
import de.ipb_halle.curator.fields.AbstractField;
import de.ipb_halle.curator.fields.MultiValueField;
import java.util.HashMap;
import java.util.Map;

/**
 *
 * @author fblocal
 */
public class Element {

    private final UUID id;

    private final ElementType type;

    private final Map<String, AbstractField> fields;

    public Element(UUID id, ElementType type) {
        this.id = id;
        this.type = type;
        this.fields = new HashMap<> ();
    }

    public Element(ElementType type) {
        this.id = UUID.randomUUID();
        this.type = type;
        this.fields = new HashMap<> ();
    }

    public static Element createDTO(ElementEntity elementEntity, ElementType type) {
        return new Element(elementEntity.getId(), type);
    }

    public ElementEntity createEntity() {
        return new ElementEntity(id, type.getId());
    }

    public void addField(AbstractField field) {
        String key = field.getFieldName();
        boolean multivalued = field.getFieldDefinition().isMultivalued();
        if(fields.containsKey(key)) {
            if (multivalued) {
                ((MultiValueField) fields.get(key)).addValue(field);
                return;
            }
            throw new UnsupportedOperationException("Multiple values for singleton field");
        } else {
            if (multivalued) {
                fields.put(key, new MultiValueField(field));
            } else {
                fields.put(key, field);
            }
        }
    }

    /**
     * Replaces the value(s) of the field with the same name.
     */
    public void setField(AbstractField field) {
        fields.remove(field.getFieldName());
        addField(field);
    }

    public void addFields(Collection<AbstractField> fields) {
        fields.stream().forEach(f -> addField(f));
    }

    public UUID getId() {
        return id;
    }

    public AbstractField getField(String fieldName) {
        return fields.get(fieldName);
    }

    public Collection<AbstractField> getFields() {
        return fields.values();
    }

    public ElementType getType() {
        return type;
    }
}
