package io.github.aegisflow.masking;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.BeanProperty;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.JsonMappingException;
import com.fasterxml.jackson.databind.deser.ContextualDeserializer;
import io.github.aegisflow.annotation.web.Sanitize;
import java.io.IOException;
import java.text.Normalizer;

public final class SanitizingStringDeserializer extends JsonDeserializer<String> implements ContextualDeserializer {
    private final boolean enabled;
    private final Sanitize configuration;

    public SanitizingStringDeserializer() {
        this(false, null);
    }

    private SanitizingStringDeserializer(boolean enabled, Sanitize configuration) {
        this.enabled = enabled;
        this.configuration = configuration;
    }

    @Override
    public String deserialize(JsonParser parser, DeserializationContext context) throws IOException {
        String value = parser.getValueAsString();
        if (value == null || !enabled) {
            return value;
        }
        if (configuration.trim()) {
            value = value.trim();
        }
        if (configuration.normalizeUnicode()) {
            value = Normalizer.normalize(value, Normalizer.Form.NFC);
        }
        if (configuration.stripHtml()) {
            value = value.replaceAll("(?is)<\\s*script\\b[^>]*>.*?<\\s*/\\s*script\\s*>", "")
                    .replaceAll("(?s)<[^>]*>", "");
        }
        return value;
    }

    @Override
    public JsonDeserializer<?> createContextual(DeserializationContext context, BeanProperty property)
            throws JsonMappingException {
        if (property == null || property.getMember() == null) {
            return this;
        }
        Sanitize annotation = property.getMember().getAnnotation(Sanitize.class);
        return annotation == null ? this : new SanitizingStringDeserializer(true, annotation);
    }
}
