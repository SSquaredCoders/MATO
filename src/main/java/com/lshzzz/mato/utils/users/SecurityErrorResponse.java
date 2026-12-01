package com.lshzzz.mato.utils.users;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.lshzzz.mato.exception.ErrorCode;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Map;

public final class SecurityErrorResponse {
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private SecurityErrorResponse() {
    }

    public static void write(HttpServletResponse response, ErrorCode error) throws IOException {
        response.setStatus(error.getStatus().value());
        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");
        MAPPER.writeValue(response.getWriter(),
            Map.of("errorCode", error.getCode(), "message", error.getMessage()));
    }
}
