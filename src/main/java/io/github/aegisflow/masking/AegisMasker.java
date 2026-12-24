package io.github.aegisflow.masking;

import io.github.aegisflow.annotation.privacy.LogIgnore;
import io.github.aegisflow.annotation.privacy.Mask;
import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.RecordComponent;
import java.util.ArrayList;
import java.util.Collection;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/** Masks annotated values and formats object graphs for safe logging. */
public final class AegisMasker {
    private final char defaultChar;

    /** Creates a masker that uses {@code *} when no custom mask character is configured. */
    public AegisMasker() {
        this('*');
    }

    /**
     * Creates a masker with a fallback masking character.
     *
     * @param defaultChar character used for default masking
     */
    public AegisMasker(char defaultChar) {
        this.defaultChar = defaultChar;
    }

    /**
     * Masks a string according to the supplied configuration.
     *
     * @param value input string, possibly {@code null}
     * @param config masking strategy and options
     * @return masked string, or the original input when it or the configuration is {@code null}
     */
    public String maskValue(String value, MaskConfig config) {
        if (value == null || config == null) {
            return value;
        }
        return switch (config.strategy()) {
            case FULL -> repeat(config.maskChar(), value.length());
            case EMAIL -> maskEmail(value, config.maskChar());
            case PHONE, CARD -> keepLast(value, config.keepLast(), config.maskChar());
            case CREDIT_CARD_FULL, BANK_ACCOUNT_FULL -> maskDigits(value, 0, config.maskChar());
            case CREDIT_CARD_PARTIAL, BANK_ACCOUNT_PARTIAL -> maskDigits(value, 4, config.maskChar());
            case PARTIAL -> partial(value, config.visibleFirst(), config.visibleLast(), config.maskChar());
            case COUNTRY_ID -> maskIdentifier(value, config.keepLast(), config.maskChar());
            case CUSTOM_REGEX -> {
                if (config.regex() == null || config.regex().isEmpty()) {
                    throw new IllegalArgumentException("CUSTOM_REGEX masking requires a non-empty regex");
                }
                yield value.replaceAll(config.regex(), Objects.requireNonNull(config.replacement(), "replacement"));
            }
        };
    }

    /**
     * Converts an object graph into log-safe maps and lists, applying {@code @Mask} and {@code @LogIgnore}.
     *
     * @param value object to format, possibly {@code null}
     * @return scalar values or a recursively formatted representation
     */
    public Object formatObject(Object value) {
        return format(value, new IdentityHashMap<>());
    }

    private Object format(Object value, IdentityHashMap<Object, Object> seen) {
        if (value == null || isScalar(value.getClass())) {
            return value;
        }
        if (seen.containsKey(value)) {
            return "[Circular]";
        }
        if (value instanceof Map<?, ?> map) {
            Map<String, Object> result = new LinkedHashMap<>();
            seen.put(value, result);
            try {
                map.forEach((key, item) -> result.put(String.valueOf(key), format(item, seen)));
                return result;
            } finally {
                seen.remove(value);
            }
        }
        if (value instanceof Collection<?> collection) {
            var result = new ArrayList<>();
            seen.put(value, result);
            try {
                collection.forEach(item -> result.add(format(item, seen)));
                return result;
            } finally {
                seen.remove(value);
            }
        }
        if (value.getClass().isArray()) {
            var result = new ArrayList<>();
            seen.put(value, result);
            try {
                for (int i = 0; i < Array.getLength(value); i++) {
                    result.add(format(Array.get(value, i), seen));
                }
                return result;
            } finally {
                seen.remove(value);
            }
        }
        Map<String, Object> result = new LinkedHashMap<>();
        seen.put(value, result);
        try {
            if (value.getClass().isRecord()) {
                formatRecord(value, result, seen);
            } else {
                formatFields(value, result, seen);
            }
            return result;
        } finally {
            seen.remove(value);
        }
    }

    private void formatRecord(Object value, Map<String, Object> result, IdentityHashMap<Object, Object> seen) {
        for (RecordComponent component : value.getClass().getRecordComponents()) {
            if (component.isAnnotationPresent(LogIgnore.class)) {
                continue;
            }
            try {
                Object member = component.getAccessor().invoke(value);
                result.put(component.getName(), formatMember(member, component.getAnnotation(Mask.class), seen));
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException("Cannot read record component " + component.getName(), e);
            }
        }
    }

    private void formatFields(Object value, Map<String, Object> result, IdentityHashMap<Object, Object> seen) {
        for (Class<?> type = value.getClass(); type != null && type != Object.class; type = type.getSuperclass()) {
            for (Field field : type.getDeclaredFields()) {
                if (java.lang.reflect.Modifier.isStatic(field.getModifiers()) || field.isSynthetic()
                        || field.isAnnotationPresent(LogIgnore.class)) {
                    continue;
                }
                try {
                    if (!field.canAccess(value)) {
                        field.setAccessible(true);
                    }
                    result.put(field.getName(), formatMember(field.get(value), field.getAnnotation(Mask.class), seen));
                } catch (ReflectiveOperationException | SecurityException e) {
                    throw new IllegalStateException("Cannot read field " + field.getName(), e);
                }
            }
        }
    }

    private Object formatMember(Object value, Mask mask, IdentityHashMap<Object, Object> seen) {
        if (value instanceof String text && mask != null) {
            return maskValue(text, MaskConfig.from(mask, defaultChar));
        }
        return format(value, seen);
    }

    private static String maskEmail(String value, char maskChar) {
        int at = value.indexOf('@');
        if (at <= 0 || at == value.length() - 1) {
            return repeat(maskChar, value.length());
        }
        int visible = Math.min(1, at);
        return value.substring(0, visible) + repeat(maskChar, at - visible) + value.substring(at);
    }

    private static String keepLast(String value, int keepLast, char maskChar) {
        int visible = Math.max(0, Math.min(keepLast, value.length()));
        return repeat(maskChar, value.length() - visible) + value.substring(value.length() - visible);
    }

    private static String partial(String value, int first, int last, char maskChar) {
        int visibleFirst = Math.max(0, Math.min(first, value.length()));
        int visibleLast = Math.max(0, Math.min(last, value.length() - visibleFirst));
        return value.substring(0, visibleFirst)
                + repeat(maskChar, value.length() - visibleFirst - visibleLast)
                + value.substring(value.length() - visibleLast);
    }

    private static String maskIdentifier(String value, int keepLast, char maskChar) {
        long characterCount = value.codePoints().filter(Character::isLetterOrDigit).count();
        int visibleCharacters = (int) Math.min(Math.max(0, keepLast), Math.max(0, characterCount - 1));
        int retained = 0;
        int visibleFrom = value.length();
        while (visibleFrom > 0 && retained < visibleCharacters) {
            int codePoint = value.codePointBefore(visibleFrom);
            visibleFrom -= Character.charCount(codePoint);
            if (Character.isLetterOrDigit(codePoint)) {
                retained++;
            }
        }

        StringBuilder masked = new StringBuilder(value.length());
        for (int offset = 0; offset < value.length();) {
            int codePoint = value.codePointAt(offset);
            if (offset < visibleFrom && Character.isLetterOrDigit(codePoint)) {
                masked.append(maskChar);
            } else {
                masked.appendCodePoint(codePoint);
            }
            offset += Character.charCount(codePoint);
        }
        return masked.toString();
    }

    private static String maskDigits(String value, int visibleDigits, char maskChar) {
        int digitCount = (int) value.codePoints().filter(Character::isDigit).count();
        int digitsToMask = Math.max(0, digitCount - visibleDigits);
        StringBuilder masked = new StringBuilder(value.length());
        for (int offset = 0; offset < value.length();) {
            int codePoint = value.codePointAt(offset);
            if (Character.isDigit(codePoint) && digitsToMask > 0) {
                masked.append(maskChar);
                digitsToMask--;
            } else {
                masked.appendCodePoint(codePoint);
            }
            offset += Character.charCount(codePoint);
        }
        return masked.toString();
    }

    private static String repeat(char maskChar, int count) {
        return String.valueOf(maskChar).repeat(Math.max(0, count));
    }

    private static boolean isScalar(Class<?> type) {
        return type.isPrimitive() || type.isEnum()
                || Number.class.isAssignableFrom(type)
                || CharSequence.class.isAssignableFrom(type)
                || Boolean.class == type || Character.class == type
                || type.getName().startsWith("java.time.")
                || java.util.Date.class.isAssignableFrom(type)
                || java.util.UUID.class == type;
    }
}
