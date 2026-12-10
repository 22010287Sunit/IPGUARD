package com.ipguard.admin;

import com.ipguard.product.service.ProductApiExceptions.BadRequest;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;

@Component
public class PasswordPolicy {
    public void validate(String password) {
        if (password == null) throw invalid();
        int characters = password.codePointCount(0, password.length());
        boolean hasSpecial = password.codePoints().anyMatch(codePoint ->
                !Character.isLetterOrDigit(codePoint) && !Character.isWhitespace(codePoint));
        if (characters < 10 || password.getBytes(StandardCharsets.UTF_8).length > 72 || !hasSpecial) {
            throw invalid();
        }
    }

    private BadRequest invalid() {
        return new BadRequest("Password must be at least 10 characters, include a special character, " +
                "and be no longer than 72 UTF-8 bytes.", "INVALID_PASSWORD");
    }
}
