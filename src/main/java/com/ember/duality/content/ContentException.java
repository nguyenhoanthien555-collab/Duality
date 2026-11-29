package com.ember.duality.content;

/**
 * Types of content loading errors with human-readable messages.
 */
public class ContentException extends RuntimeException {

    /** In-process exceptions are never serialized; the id only pins the class shape. */
    private static final long serialVersionUID = 1L;

    private final String sourceId;
    private final String entryId;
    private final ContentErrorType errorType;

    public ContentException(String sourceId, String entryId, ContentErrorType type, String detail) {
        super("[" + sourceId + "/" + entryId + "] " + type.label + ": " + detail);
        this.sourceId = sourceId;
        this.entryId = entryId;
        this.errorType = type;
    }

    public String getSourceId() { return sourceId; }
    public String getEntryId() { return entryId; }
    public ContentErrorType getErrorType() { return errorType; }

    public enum ContentErrorType {
        MISSING_ID("MISSING_ID"),
        DUPLICATE_ID("DUPLICATE_ID"),
        MISSING_REFERENCE("MISSING_REFERENCE"),
        INVALID_ENUM("INVALID_ENUM"),
        INVALID_CATEGORY("INVALID_CATEGORY"),
        INVALID_PRIORITY("INVALID_PRIORITY"),
        CYCLIC_REFERENCE("CYCLIC_REFERENCE"),
        INVALID_TAG("INVALID_TAG"),
        SCHEMA_VIOLATION("SCHEMA_VIOLATION"),
        PARSE_ERROR("PARSE_ERROR");

        public final String label;
        ContentErrorType(String l) { label = l; }
    }
}
