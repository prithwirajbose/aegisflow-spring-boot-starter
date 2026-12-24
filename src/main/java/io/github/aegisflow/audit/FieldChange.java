package io.github.aegisflow.audit;

public record FieldChange(String path, Object oldValue, Object newValue) {
}
