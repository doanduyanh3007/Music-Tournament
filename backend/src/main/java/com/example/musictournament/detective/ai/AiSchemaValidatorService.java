package com.example.musictournament.detective.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.networknt.schema.JsonSchema;
import com.networknt.schema.JsonSchemaFactory;
import com.networknt.schema.SpecVersion;
import com.networknt.schema.ValidationMessage;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;

import java.io.InputStream;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

@Service
public class AiSchemaValidatorService {

    private final ObjectMapper objectMapper;
    private final JsonSchemaFactory schemaFactory = JsonSchemaFactory.getInstance(SpecVersion.VersionFlag.V202012);
    private final Map<String, JsonSchema> schemaCache = new ConcurrentHashMap<>();

    public AiSchemaValidatorService(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public JsonNode parseAndValidate(String rawJson, String schemaFileName) {
        if (rawJson == null || rawJson.isBlank()) {
            throw new IllegalArgumentException("Đầu ra AI rỗng cho schema " + schemaFileName);
        }
        String cleaned = stripCodeFences(rawJson.trim());
        JsonNode node;
        try {
            node = objectMapper.readTree(cleaned);
        } catch (Exception ex) {
            throw new IllegalArgumentException("Đầu ra AI không phải JSON hợp lệ (" + schemaFileName + "): " + ex.getMessage());
        }

        JsonSchema schema = schemaCache.computeIfAbsent(schemaFileName, this::loadSchema);
        Set<ValidationMessage> errors = schema.validate(node);
        if (!errors.isEmpty()) {
            String details = errors.stream()
                    .map(ValidationMessage::getMessage)
                    .limit(5)
                    .collect(Collectors.joining("; "));
            throw new IllegalArgumentException("Đầu ra AI vi phạm JSON Schema [" + schemaFileName + "]: " + details);
        }
        return node;
    }

    private JsonSchema loadSchema(String schemaFileName) {
        String path = "schemas/detective/" + schemaFileName;
        ClassPathResource resource = new ClassPathResource(path);
        try (InputStream is = resource.getInputStream()) {
            return schemaFactory.getSchema(is);
        } catch (Exception ex) {
            throw new IllegalStateException("Không thể đọc JSON Schema tại " + path, ex);
        }
    }

    private String stripCodeFences(String text) {
        if (text.startsWith("```")) {
            int firstNewline = text.indexOf('\n');
            int lastFence = text.lastIndexOf("```");
            if (firstNewline > 0 && lastFence > firstNewline) {
                return text.substring(firstNewline + 1, lastFence).trim();
            }
        }
        return text;
    }
}
