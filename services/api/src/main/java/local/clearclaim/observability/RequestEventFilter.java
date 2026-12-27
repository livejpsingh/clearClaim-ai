package local.clearclaim.observability;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
public class RequestEventFilter extends OncePerRequestFilter {
    private static final Logger log = LoggerFactory.getLogger(RequestEventFilter.class);

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Instant started = Instant.now();
        try { chain.doFilter(request, response); }
        finally {
            if (request.getRequestURI().startsWith("/api/"))
                log.info("API request completed method={} path={} status={} elapsedMs={} principal={}", request.getMethod(),
                    request.getRequestURI(), response.getStatus(), Duration.between(started, Instant.now()).toMillis(),
                    request.getUserPrincipal() == null ? "anonymous" : request.getUserPrincipal().getName());
        }
    }
}
