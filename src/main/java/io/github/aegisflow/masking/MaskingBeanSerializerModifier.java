package io.github.aegisflow.masking;

import com.fasterxml.jackson.databind.BeanDescription;
import com.fasterxml.jackson.databind.JsonSerializer;
import com.fasterxml.jackson.databind.SerializationConfig;
import com.fasterxml.jackson.databind.ser.BeanPropertyWriter;
import com.fasterxml.jackson.databind.ser.BeanSerializerModifier;
import io.github.aegisflow.annotation.privacy.LogIgnore;
import io.github.aegisflow.annotation.privacy.Mask;
import java.util.Iterator;
import java.util.List;

/** Applies property-level masking serializers to Jackson bean serializers. */
public final class MaskingBeanSerializerModifier extends BeanSerializerModifier {
    private final AegisMasker masker;
    private final char defaultChar;

    /**
     * Creates a modifier that serializes masked string properties using the configured character.
     *
     * @param masker masker used for values and nested objects
     * @param defaultChar fallback masking character
     */
    public MaskingBeanSerializerModifier(AegisMasker masker, char defaultChar) {
        this.masker = masker;
        this.defaultChar = defaultChar;
    }

    @Override
    public List<BeanPropertyWriter> changeProperties(
            SerializationConfig config, BeanDescription beanDesc, List<BeanPropertyWriter> properties) {
        Iterator<BeanPropertyWriter> iterator = properties.iterator();
        while (iterator.hasNext()) {
            BeanPropertyWriter writer = iterator.next();
            if (writer.getMember().hasAnnotation(LogIgnore.class)) {
                iterator.remove();
                continue;
            }
            Mask mask = writer.getMember().getAnnotation(Mask.class);
            if (mask != null && writer.getType().isTypeOrSubTypeOf(String.class)) {
                writer.assignSerializer(new MaskedStringSerializer(masker, MaskConfig.from(mask, defaultChar)));
            }
        }
        return properties;
    }

    /** Serializes a string property after applying its declared mask. */
    private static final class MaskedStringSerializer extends JsonSerializer<Object> {
        private final AegisMasker masker;
        private final MaskConfig config;

        private MaskedStringSerializer(AegisMasker masker, MaskConfig config) {
            this.masker = masker;
            this.config = config;
        }

        @Override
        public void serialize(Object value, com.fasterxml.jackson.core.JsonGenerator generator,
                com.fasterxml.jackson.databind.SerializerProvider provider) throws java.io.IOException {
            if (value == null) {
                provider.defaultSerializeNull(generator);
            } else if (value instanceof String text) {
                generator.writeString(masker.maskValue(text, config));
            } else {
                provider.defaultSerializeValue(value, generator);
            }
        }
    }
}
