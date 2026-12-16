\connect curator
\connect - curator

/*
 * test data model
 */

INSERT INTO element_types (element_class, id, name, description, ui_color) VALUES
    ('NODE', 'ORGANISM', 'Organism', 'Living cellular organism', 0x297e00),
    ('NODE', 'COMPOUND', 'Compound', 'Chemical compound, ideally produced by a living organism and thus a natural product', 0x343ea0),
    ('NODE', 'DISEASE', 'Disease', 'A condition that impairs the normal functioning of the body or one of its parts, and it is typically associated with specific symptoms and signs.', 0xb1002a),
    ('NODE', 'SYNONYM', 'Synonym', 'Alternative name of an entity, optionally typed and with provenance', 0x996600),
    ('NODE', 'SOURCE', 'Source', 'Bibliographic source (paper, book, database, ...) from which a statement was taken', 0x660099),
    ('EDGE', 'TREATS', 'treats', 'Agent beneficially influences condition', 0x0),
    ('EDGE', 'PRODUCES', 'produces', 'Living organism is capable to produce a natural product', 0x0),
    ('EDGE', 'HAS_SYNONYM', 'has synonym', 'Entity is known by an alternative name', 0x0),
    ('EDGE', 'SOURCED_FROM', 'sourced from', 'Statement was taken from a bibliographic source', 0x0);

INSERT INTO relation_types (left_type_id, relation_type_id, right_type_id) VALUES
    ('ORGANISM','TREATS','DISEASE'),
    ('ORGANISM','PRODUCES','COMPOUND'),
    ('ORGANISM','HAS_SYNONYM','SYNONYM'),
    ('COMPOUND','HAS_SYNONYM','SYNONYM'),
    ('DISEASE','HAS_SYNONYM','SYNONYM'),
    ('SYNONYM','SOURCED_FROM','SOURCE'),
    ('TREATS','SOURCED_FROM','SOURCE'),
    ('PRODUCES','SOURCED_FROM','SOURCE');

INSERT INTO field_definitions (field_type, element_type_id, graph_export_order, name, description, mandatory, multivalued) VALUES
/* 1 */
    ('TEXT',    'ORGANISM', 1,    'primary name', 'primary node name', false, false),
    ('TEXT',    'COMPOUND', 1,    'primary name', 'primary node name', false, false),
    ('TEXT',    'DISEASE',  1,    'primary name', 'primary node name', false, false),
    ('TEXT',    'ORGANISM', null, 'synonym', 'alternative node names', false, true),
    ('TEXT',    'COMPOUND', null, 'synonym', 'alternative node names', false, true),
/* 6 */
    ('TEXT',    'DISEASE',  null, 'synonym', 'alternative node names', false, true),
    ('INTEGER', 'ORGANISM', null, 'NCBItaxonId', 'link to the NCBI taxonomy', false, false),
    ('ENUM',    'ORGANISM', null, 'Growth form', 'whether the plant grows as herb, shrub or tree', false, false),
/* 9 */
    ('TEXT',    'SYNONYM', 1,    'value', 'the name carried by the synonym', true, false),
/* 10 */
    ('ENUM',    'SYNONYM', 2,    'kind', 'synonym type (e.g. scientific name, misnomer)', false, false),
/* 11 */
    ('TEXT',    'SYNONYM', null, 'stableId', 'persistent identifier of the synonym as used by its source', false, false),
/* 12 */
    ('TEXT',    'SOURCE', 1,     'primary name', 'title of the source', true, false),
/* 13 */
    ('ENUM',    'SOURCE', 2,     'kind', 'kind of source (paper, book, database, ...)', false, false),
/* 14 */
    ('TEXT',    'SOURCE', 3,     'url', 'URL of the source', false, false),
/* 15 */
    ('REAL',    'SOURCE', 4,     'reliability', 'intrinsic trust in the source', false, false),
/* 16 */
    ('TEXT',    'SOURCE', null,  'stableId', 'persistent identifier of the source (e.g. DOI)', false, false),
/* 17 */
    ('REAL',    'SOURCED_FROM', null, 'confidence', 'confidence of the statement as reported by the source', false, false),
/* 18 */
    ('TEXT',    'SOURCED_FROM', null, 'date', 'date the statement was taken from the source', false, false);

INSERT INTO dyn_enums (field_id, label, description) VALUES
    (8, 'HERB', 'plant growing as a herb'),
    (8, 'SHRUB', 'plant growing as a shrub'),
    (8, 'TREE', 'plant growing as a tree'),
    (10, 'SYNONYM', 'generic synonym (http://purl.obolibrary.org/obo/ncbitaxon#synonym)'),
    (10, 'SCIENTIFIC_NAME', 'scientific name (http://purl.obolibrary.org/obo/ncbitaxon#scientific_name)'),
    (10, 'EQUIVALENT_NAME', 'equivalent name (http://purl.obolibrary.org/obo/ncbitaxon#equivalent_name)'),
    (10, 'BLAST_NAME', 'blast name (http://purl.obolibrary.org/obo/ncbitaxon#blast_name)'),
    (10, 'GENBANK_COMMON_NAME', 'genbank common name (http://purl.obolibrary.org/obo/ncbitaxon#genbank_common_name)'),
    (10, 'IN_PART', 'in-part (http://purl.obolibrary.org/obo/ncbitaxon#in_part)'),
    (10, 'LAYPERSON', 'layperson synonym (http://purl.obolibrary.org/obo/OMO_0003003)'),
    (10, 'MISSPELLING', 'misspelling (http://purl.obolibrary.org/obo/OMO_0003006)'),
    (10, 'MISNOMER', 'misnomer (http://purl.obolibrary.org/obo/OMO_0003007)'),
    (10, 'ACRONYM', 'acronym (http://purl.obolibrary.org/obo/OMO_0003012)'),
    (13, 'PAPER', 'scientific paper or journal article'),
    (13, 'BOOK', 'book or book chapter'),
    (13, 'DATABASE', 'curated database or repository');

/*
 * test data source
 */
INSERT INTO data_sources (id, description, handler, source_url) VALUES
    ('OWL_ORGANISMS', 'OWL source of test data', 'de.ipb_halle.curator.source.ontology.OntologyImportHandler', 'file:test.owl'),
    ('CSV_ORGANISMS', 'CSV source of test data', 'de.ipb_halle.curator.source.testHandler.TestOrganismImportHandler', 'file:testOrganisms.csv');

INSERT INTO data_source_parameters (id, name, description, value) VALUES
    ('OWL_ORGANISMS', 'QUERY', 'SPARQL query for the import of owl data',
            'PREFIX syntax: <http://www.w3.org/1999/02/22-rdf-syntax-ns#>
            PREFIX owl: <http://www.w3.org/2002/07/owl#>
            PREFIX ncbitaxon: <http://purl.obolibrary.org/obo/ncbitaxon#>
            SELECT ?class ?id WHERE {
            ?class syntax:type owl:Class
            . ?class ncbitaxon:has_rank ?rank
            . BIND(STRAFTER(STR(?class), "http://purl.obolibrary.org/obo/NCBITaxon_") AS ?id)
            }'),
    ('OWL_ORGANISMS', 'SYNONYM_MATCH', 'a re-import matches synonyms by name and kind (STRICT, NAME_ONLY, EXCLUDING)', 'STRICT');

INSERT INTO element_mappings (data_source_id, element_type_id, source_field_name, identity_mapping, multivalued) VALUES
    ('OWL_ORGANISMS', 'ORGANISM', 'id', 'ORGANISM:NCBItaxonId', false),
    ('CSV_ORGANISMS', 'ORGANISM', 'ncbitaxon', 'ORGANISM:NCBItaxonId', false);

INSERT INTO field_mappings (data_source_id, source_field_name, mapping, multivalued) VALUES
    ('OWL_ORGANISMS', 'http://purl.obolibrary.org/obo/OMO_0003003', 'SYNONYM:kind=LAYPERSON', true),
    ('OWL_ORGANISMS', 'http://purl.obolibrary.org/obo/OMO_0003006', 'SYNONYM:kind=MISSPELLING', true),
    ('OWL_ORGANISMS', 'http://purl.obolibrary.org/obo/OMO_0003007', 'SYNONYM:kind=MISNOMER', true),
    ('OWL_ORGANISMS', 'http://purl.obolibrary.org/obo/OMO_0003012', 'SYNONYM:kind=ACRONYM', true),
    ('OWL_ORGANISMS', 'http://purl.obolibrary.org/obo/ncbitaxon#blast_name', 'SYNONYM:kind=BLAST_NAME', true),
    ('OWL_ORGANISMS', 'http://purl.obolibrary.org/obo/ncbitaxon#equivalent_name', 'SYNONYM:kind=EQUIVALENT_NAME', true),
    ('OWL_ORGANISMS', 'http://purl.obolibrary.org/obo/ncbitaxon#genbank_common_name', 'SYNONYM:kind=GENBANK_COMMON_NAME', true),
    ('OWL_ORGANISMS', 'http://purl.obolibrary.org/obo/ncbitaxon#in_part', 'SYNONYM:kind=IN_PART', true),
    ('OWL_ORGANISMS', 'http://purl.obolibrary.org/obo/ncbitaxon#scientific_name', 'SYNONYM:kind=SCIENTIFIC_NAME', true),
    ('OWL_ORGANISMS', 'http://purl.obolibrary.org/obo/ncbitaxon#synonym', 'SYNONYM:value', true),
    ('CSV_ORGANISMS', 'primary name', 'ORGANISM:primary name', false),
    ('CSV_ORGANISMS', 'growth form', 'ORGANISM:Growth form', false),
    ('CSV_ORGANISMS', 'synonym', 'ORGANISM:synonym', false);

