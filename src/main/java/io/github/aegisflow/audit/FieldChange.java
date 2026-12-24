package io.github.aegisflow.audit;

/**
 * Describes one changed value in an audit comparison.
 *
 * @param path dotted member path, with bracketed indices for collections
 * @param oldValue value before the change, possibly masked
 * @param newValue value after the change, possibly masked
 */
public record FieldChange(String path, Object oldValue, Object newValue) {
}
