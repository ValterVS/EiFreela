package br.dev.valtersilva.eifreela.shared;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
class LocalRequestFilter extends OncePerRequestFilter {
    private static final String LOOPBACK = "(?:localhost|127\\.0\\.0\\.1|\\[::1\\])";
    private static final Pattern HOST = Pattern.compile("(?:" + LOOPBACK + "|backend)(?::[0-9]{1,5})?", Pattern.CASE_INSENSITIVE);
    private static final Pattern ORIGIN = Pattern.compile("https?://" + LOOPBACK + "(?::[0-9]{1,5})?", Pattern.CASE_INSENSITIVE);

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
        throws ServletException, IOException {
        String host = request.getHeader("Host");
        String origin = request.getHeader("Origin");
        boolean directCrossOrigin = host != null && !host.toLowerCase(java.util.Locale.ROOT).matches("backend(?::[0-9]{1,5})?")
            && origin != null && !origin.equalsIgnoreCase("http://" + host) && !origin.equalsIgnoreCase("https://" + host);
        if (directCrossOrigin || (host != null && !HOST.matcher(host).matches())
            || (origin != null && !ORIGIN.matcher(origin).matches())
            || "cross-site".equals(request.getHeader("Sec-Fetch-Site"))) {
            response.setStatus(HttpServletResponse.SC_FORBIDDEN);
            response.setContentType("application/problem+json");
            response.getWriter().write("""
                {"status":403,"code":"local_origin_required","detail":"A API aceita somente acesso local."}
                """);
            return;
        }
        chain.doFilter(request, response);
    }
}
