package id.bni.nara.common.security;

import id.bni.nara.common.api.ApiResponse;
import id.bni.nara.common.exception.ErrorResponseFactory;
import id.bni.nara.common.exception.error.BusinessException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.util.List;

@Component
@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtService jwtService;
    private final SessionValidationPort sessionValidationPort;
    private final ObjectMapper objectMapper;

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith("Bearer ")) {
            String token = header.substring(7).trim();
            if (!token.isEmpty()) {
                try {
                    AuthPrincipal principal = jwtService.parseAccessToken(token);
                    sessionValidationPort.validateActiveSessionAndUser(principal);
                    var authorities = List.of(new SimpleGrantedAuthority("ROLE_" + principal.role()));
                    var auth = new UsernamePasswordAuthenticationToken(principal, null, authorities);
                    SecurityContextHolder.getContext().setAuthentication(auth);
                } catch (BusinessException ex) {
                    SecurityContextHolder.clearContext();
                    response.setStatus(ex.getHttpStatus().value());
                    response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                    response.setCharacterEncoding("UTF-8");
                    objectMapper.writeValue(
                            response.getWriter(),
                            ApiResponse.error(ErrorResponseFactory.build(
                                    ex.getErrorCode(),
                                    ex.getMessage(),
                                    request.getRequestURI(),
                                    ErrorResponseFactory.generateTraceId(),
                                    ex.getDetails(),
                                    null
                            ))
                    );
                    return;
                }
            }
        }
        filterChain.doFilter(request, response);
    }
}
