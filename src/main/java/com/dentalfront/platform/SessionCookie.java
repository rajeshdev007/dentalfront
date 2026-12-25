package com.dentalfront.platform;

import jakarta.servlet.http.HttpServletResponse;
import jakarta.ws.rs.core.Cookie;
import java.util.Map;

/** The cookie that holds the session's secret. Scripts cannot read it and other sites cannot send it. */
public record SessionCookie(boolean secure) {
    private static final String NAME = "session";

    /** The secret, or an empty text when there is no cookie. */
    public static String read(Map<String, Cookie> cookies) {
        Cookie cookie = cookies.get(NAME);
        return cookie == null ? "" : cookie.getValue();
    }

    public void give(HttpServletResponse response, String token) {
        write(response, token, "");
    }

    public void remove(HttpServletResponse response) {
        write(response, "", "; Max-Age=0");
    }

    private void write(HttpServletResponse response, String value, String more) {
        response.addHeader("Set-Cookie", NAME + "=" + value + "; Path=/v1; HttpOnly; SameSite=Strict" + (secure ? "; Secure" : "") + more);
    }
}
