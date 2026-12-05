package com.melo.auth;

import com.google.gson.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.util.Locale;
import java.util.Map;

public final class Json {
    private static final Gson GSON = new Gson();
    private Json() {}
    public static void send(HttpServletResponse response, int status, Object body) throws IOException {
        response.setStatus(status); response.setCharacterEncoding("UTF-8");
        response.setContentType("application/json"); GSON.toJson(status < 400 ? Map.of("ok", true, "data", body) : body, response.getWriter());
    }
    public static void error(HttpServletResponse response, AccountException e) throws IOException {
        send(response, e.status(), Map.of("ok", false, "error", new Error(e.code(), e.getMessage(), e.field())));
    }
    private record Error(String code, String message, String field) {}
    public static JsonObject body(HttpServletRequest request) throws IOException {
        String type = request.getContentType();
        if (type == null || !type.split(";", 2)[0].strip().toLowerCase(Locale.ROOT).equals("application/json"))
            throw new AccountException(415, "JSON_REQUIRED", "Send an application/json request.", null);
        request.setCharacterEncoding("UTF-8");
        char[] chars = new char[8193]; int used = 0, n;
        var reader = request.getReader();
        while (used < chars.length && (n = reader.read(chars, used, chars.length - used)) != -1) used += n;
        if (used > 8192) throw new AccountException(413, "REQUEST_TOO_LARGE", "Request is too large.", null);
        try {
            JsonElement element = JsonParser.parseString(new String(chars, 0, used));
            if (!element.isJsonObject()) throw new JsonParseException("Object required");
            return element.getAsJsonObject();
        } catch (JsonParseException | IllegalStateException e) {
            throw new AccountException(400, "INVALID_JSON", "Send a valid JSON object.", null);
        }
    }
    public static String string(JsonObject object, String key) {
        var value = object.get(key);
        if (value == null || value.isJsonNull()) return null;
        if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString())
            throw new AccountException(400, "INVALID_FIELD", key + " must be text.", key);
        return value.getAsString();
    }
}
