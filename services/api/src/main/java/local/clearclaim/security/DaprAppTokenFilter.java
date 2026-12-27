package local.clearclaim.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
public class DaprAppTokenFilter extends OncePerRequestFilter {
    private final byte[] expected;

    public DaprAppTokenFilter(@Value("${app.app-api-token}") String appToken) {
        this.expected = appToken.getBytes(StandardCharsets.UTF_8);
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        var path = request.getRequestURI();
        return "/api/health".equals(path) || "/actuator/health".equals(path) || "/actuator/prometheus".equals(path);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
        throws ServletException, IOException {
        var token = request.getHeader("dapr-api-token");
        if (token == null || !MessageDigest.isEqual(expected, token.getBytes(StandardCharsets.UTF_8))) {
            response.sendError(HttpServletResponse.SC_UNAUTHORIZED, "Request must arrive through an authenticated Dapr sidecar");
            return;
        }
        chain.doFilter(request, response);
    }
}
