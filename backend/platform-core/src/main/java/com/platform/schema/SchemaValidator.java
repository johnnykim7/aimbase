package com.platform.schema;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.networknt.schema.Error;
import com.networknt.schema.Schema;
import com.networknt.schema.SchemaRegistry;
import com.networknt.schema.SpecificationVersion;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Component
public class SchemaValidator {

    private static final Logger log = LoggerFactory.getLogger(SchemaValidator.class);

    private final ObjectMapper objectMapper;
    // networknt 2.0.0: JsonSchemaFactory → SchemaRegistry, SpecVersion.VersionFlag.V7 → SpecificationVersion.DRAFT_7
    private final SchemaRegistry schemaRegistry;

    public SchemaValidator(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
        this.schemaRegistry = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_7);
    }

    public ValidationResult validate(Map<String, Object> jsonSchema, Map<String, Object> data) {
        try {
            JsonNode schemaNode = objectMapper.valueToTree(jsonSchema);
            JsonNode dataNode = objectMapper.valueToTree(data);

            // networknt 2.0.0: getSchema(JsonNode) → Schema, validate(JsonNode) → List<Error>
            Schema schema = schemaRegistry.getSchema(schemaNode);
            List<Error> errors = schema.validate(dataNode);

            if (errors.isEmpty()) {
                return ValidationResult.success();
            }
            List<String> messages = errors.stream()
                    .map(Error::getMessage)
                    .toList();
            return ValidationResult.failure(messages);
        } catch (Exception e) {
            log.error("Schema validation error", e);
            return ValidationResult.failure("Validation error: " + e.getMessage());
        }
    }

    /**
     * CR-257: 모델은 쓰지 않는 선택 항목을 생략하는 대신 null 로 적기도 한다. 스키마가 null 을 받지 않으면 그 항목을 뺀다.
     * 필수 항목, null 을 받는 항목, 타입을 적지 않은 항목은 그대로 두어 검사가 판정한다.
     */
    public static Map<String, Object> omitOptionalNulls(Map<String, Object> jsonSchema, Map<String, Object> data) {
        if (!(jsonSchema.get("properties") instanceof Map<?, ?> properties)) return data;
        List<?> required = jsonSchema.get("required") instanceof List<?> r ? r : List.of();
        Map<String, Object> out = new LinkedHashMap<>();
        data.forEach((name, value) -> {
            Map<String, Object> property = asSchema(properties.get(name));
            if (value == null && !required.contains(name) && rejectsNull(property)) return;
            out.put(name, omitInside(property, value));
        });
        return out;
    }

    @SuppressWarnings("unchecked")
    private static Object omitInside(Map<String, Object> schema, Object value) {
        if (schema == null) return value;
        if (value instanceof Map<?, ?> object) return omitOptionalNulls(schema, (Map<String, Object>) object);
        Map<String, Object> items = asSchema(schema.get("items"));
        if (items != null && value instanceof List<?> list) {
            List<Object> out = new ArrayList<>(list.size());
            list.forEach(item -> out.add(omitInside(items, item)));
            return out;
        }
        return value;
    }

    private static boolean rejectsNull(Map<String, Object> schema) {
        if (schema == null) return false;
        Object type = schema.get("type");
        return type instanceof List<?> types ? !types.contains("null") : type != null && !"null".equals(type);
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> asSchema(Object node) {
        return node instanceof Map<?, ?> map ? (Map<String, Object>) map : null;
    }

    public record ValidationResult(boolean valid, List<String> errors) {

        public static ValidationResult success() {
            return new ValidationResult(true, List.of());
        }

        public static ValidationResult failure(String error) {
            return new ValidationResult(false, List.of(error));
        }

        public static ValidationResult failure(List<String> errors) {
            return new ValidationResult(false, errors);
        }
    }
}
