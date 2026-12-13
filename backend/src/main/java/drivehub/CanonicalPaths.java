package drivehub;

import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.util.regex.Pattern;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
class CanonicalPaths extends OncePerRequestFilter {
    private static final Pattern ROUTE = Pattern.compile(
            "/(?:healthz?|docs(?:/oauth2-redirect)?|redoc|openapi[.]json|api/(?:health|auth/(?:login|register)"
            + "|purchases/me|vehicles(?:/[^/]+(?:/purchase|/restock)?)?))/");

    @Override protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                             FilterChain chain) throws ServletException, IOException {
        String path = request.getRequestURI();
        if (!request.getMethod().equals("OPTIONS") && ROUTE.matcher(path).matches()) {
            String query = request.getQueryString();
            response.setStatus(307);
            response.setHeader("Location",path.substring(0,path.length()-1) + (query == null ? "" : "?" + query));
            return;
        }
        chain.doFilter(request,response);
    }
}
