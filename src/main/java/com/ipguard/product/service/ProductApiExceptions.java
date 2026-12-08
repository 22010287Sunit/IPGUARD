package com.ipguard.product.service;

public final class ProductApiExceptions {
    private ProductApiExceptions() { }

    public static class NotFound extends RuntimeException {
        public NotFound(String resource, Object id) { super(resource + " " + id + " was not found."); }
    }

    public static class Duplicate extends RuntimeException {
        private final String code;
        public Duplicate(String message) { this(message, "DUPLICATE_RESOURCE"); }
        public Duplicate(String message, String code) { super(message); this.code = code; }
        public String getCode() { return code; }
    }

    public static class Conflict extends RuntimeException {
        private final String code;
        public Conflict(String message, String code) { super(message); this.code = code; }
        public String getCode() { return code; }
    }

    public static class BadRequest extends RuntimeException {
        private final String code;
        public BadRequest(String message, String code) { super(message); this.code = code; }
        public String getCode() { return code; }
    }

    public static class Forbidden extends RuntimeException {
        public Forbidden() { super("The authenticated user does not have the required permission for this resource."); }
    }
}
