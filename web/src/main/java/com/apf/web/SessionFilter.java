package com.apf.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.util.*;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/** Gives every visitor (browser) their own in-memory Ledger, keyed by a cookie, so many people can use the demo at once. */
@Component
public class SessionFilter extends OncePerRequestFilter {
    private static final int MAX_SESSIONS = 2000;
    private static final ThreadLocal<Ledger> CURRENT = new ThreadLocal<>();
    private final Map<String, Ledger> sessions = Collections.synchronizedMap(new LinkedHashMap<>(16, 0.75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<String, Ledger> e) { return size() > MAX_SESSIONS; }
    });

    static Ledger current() { return CURRENT.get(); }

    @Override protected boolean shouldNotFilter(HttpServletRequest req) { return !req.getRequestURI().startsWith("/api/"); }

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain) throws ServletException, IOException {
        String id = null;
        if (req.getCookies() != null)
            for (Cookie c : req.getCookies()) if (c.getName().equals("apf")) id = c.getValue();
        if (id == null || id.length() != 36) {
            id = UUID.randomUUID().toString();
            res.addHeader("Set-Cookie", "apf=" + id + "; Path=/; Max-Age=86400; HttpOnly; SameSite=Lax");
        }
        CURRENT.set(sessions.computeIfAbsent(id, k -> new Ledger()));
        try { chain.doFilter(req, res); } finally { CURRENT.remove(); }
    }
}
