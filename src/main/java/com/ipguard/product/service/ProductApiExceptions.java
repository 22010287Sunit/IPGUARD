package com.ipguard.product.service;

public final class ProductApiExceptions {
    private ProductApiExceptions() { }

    public static class NotFound extends RuntimeException {
        public NotFound(String resource, Object id) { super(resource + " " + id + " was not found."); }
    }

    public static class Duplicate extends RuntimeException {
        public Duplicate(String message) { super(message); }
    }

    public static class Forbidden extends RuntimeException {
        public Forbidden() { super("The authenticated user does not have the required global permission."); }
    }
}
