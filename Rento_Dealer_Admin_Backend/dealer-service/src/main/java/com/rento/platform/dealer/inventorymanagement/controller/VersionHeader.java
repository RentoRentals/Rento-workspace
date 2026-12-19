package com.rento.platform.dealer.inventorymanagement.controller;

import com.rento.platform.foundation.api.ApiException;
import org.springframework.http.HttpStatus;

public final class VersionHeader {
    private VersionHeader() {
    }

    public static Integer parse(String ifMatch) {
        if (ifMatch == null || ifMatch.isBlank() || ifMatch.equals("*")) {
            return null;
        }
        String value = ifMatch.startsWith("W/") ? ifMatch.substring(2) : ifMatch;
        value = value.replace("\"", "");
        try {
            int version = Integer.parseInt(value);
            if (version < 0) {
                throw new NumberFormatException();
            }
            return version;
        } catch (NumberFormatException exception) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_IF_MATCH",
                    "If-Match must contain a non-negative resource version.");
        }
    }

    public static String etag(int version) {
        return "\"" + version + "\"";
    }
}
