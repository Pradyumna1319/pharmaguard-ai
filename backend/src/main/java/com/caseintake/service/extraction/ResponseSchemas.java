package com.caseintake.service.extraction;

import com.caseintake.model.catalog.FieldDefinition;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.util.List;
import org.springframework.stereotype.Component;

/** The JSON schema each answer must follow, generated from the catalog. */
@Component
public class ResponseSchemas {

    private final ObjectMapper mapper = new ObjectMapper();

    public ObjectNode caseSearchSchema() {
        ObjectNode patient = object();
        ObjectNode properties = patient.putObject("properties");
        properties.set("label", type("string"));
        properties.set("description", type("string"));
        for (String element : List.of("identifiable", "reporter", "suspectDrug", "adverseEvent")) {
            properties.set(element, type("boolean"));
        }
        require(patient, "label", "description", "identifiable", "reporter", "suspectDrug", "adverseEvent");

        ObjectNode root = object();
        root.putObject("properties").set("patients", array(patient));
        return require(root, "patients");
    }

    public ObjectNode extractionSchema(List<FieldDefinition> fields) {
        ObjectNode byId = object();
        ObjectNode properties = byId.putObject("properties");
        ArrayNode required = byId.putArray("required");
        for (FieldDefinition field : fields) {
            properties.set(field.id(), answerSchema(field));
            required.add(field.id());
        }
        ObjectNode root = object();
        root.putObject("properties").set("fields", byId);
        return require(root, "fields");
    }

    private ObjectNode answerSchema(FieldDefinition field) {
        ObjectNode quote = object();
        quote.putObject("properties").<ObjectNode>set("quote", type("string")).set("context", type("string"));
        require(quote, "quote", "context");

        ObjectNode answer = object();
        ObjectNode properties = answer.putObject("properties");
        properties.set("status", choice(List.of("extracted", "unknown", "conflict")));
        properties.set("value", valueSchema(field));
        properties.set("confidence", choice(List.of("high", "medium", "low")));
        properties.set("derived", type("boolean"));
        properties.set("quotes", array(quote));
        properties.set("note", type("string"));
        return require(answer, "status");
    }

    private ObjectNode valueSchema(FieldDefinition field) {
        List<String> codes = field.options().stream().map(FieldDefinition.Option::code).toList();
        return switch (field.type()) {
            case STRING, DATE -> type("string");
            case INTEGER -> type("integer");
            case NUMBER -> type("number");
            case CODED -> choice(codes);
            case CODED_MULTI -> array(choice(codes));
            case STRING_LIST -> array(type("string"));
        };
    }

    private ObjectNode type(String name) {
        return mapper.createObjectNode().put("type", name);
    }

    private ObjectNode object() {
        return type("object");
    }

    private ObjectNode array(ObjectNode items) {
        ObjectNode array = type("array");
        array.set("items", items);
        return array;
    }

    private ObjectNode choice(List<String> values) {
        ObjectNode node = type("string");
        ArrayNode options = node.putArray("enum");
        values.forEach(options::add);
        return node;
    }

    private static ObjectNode require(ObjectNode node, String... names) {
        ArrayNode required = node.putArray("required");
        for (String name : names) {
            required.add(name);
        }
        return node;
    }
}
