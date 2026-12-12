package com.ipguard.security;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.http.HttpStatus;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.csrf.CsrfTokenRequestHandler;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;
import org.springframework.security.web.csrf.XorCsrfTokenRequestAttributeHandler;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.util.StringUtils;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;

@Configuration(proxyBeanMethods = false)
@EnableMethodSecurity
public class SecurityConfiguration {
    @Bean PasswordEncoder passwordEncoder() { return new BCryptPasswordEncoder(); }

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http,
                                            com.ipguard.product.service.GlobalPermissionAuthorizer authorizer,
                                            org.springframework.jdbc.core.JdbcTemplate jdbc) throws Exception {
        CookieCsrfTokenRepository csrf = CookieCsrfTokenRepository.withHttpOnlyFalse();
        csrf.setCookieName("XSRF-TOKEN");
        csrf.setHeaderName("X-XSRF-TOKEN");
        http.authorizeHttpRequests(a -> a.dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers("/api/auth/login").permitAll()
                        .requestMatchers("/api/admin/**").access((authentication, context) -> {
                            var current = authentication.get();
                            var state = context.getRequest().getAttribute(AccountAccessFilter.ACCOUNT_STATE_ATTRIBUTE);
                            if (state instanceof AccountAccessFilter.AccountState accountState && accountState.mustChangePassword()) {
                                    context.getRequest().setAttribute("IPGUARD_PASSWORD_CHANGE_REQUIRED", Boolean.TRUE);
                                    return new AuthorizationDecision(false);
                            }
                            return new AuthorizationDecision(authorizer.hasGlobalPermission(current, "ADMINISTER"));
                        })
                        .requestMatchers("/api/verify/status-observations/*/submit").authenticated()
                        .requestMatchers("/api/verify/protection-observations/*/submit").authenticated()
                        .anyRequest().authenticated())
                .csrf(c -> c.csrfTokenRepository(csrf)
                        .csrfTokenRequestHandler(new SpaCsrfTokenRequestHandler()))
                .exceptionHandling(e -> e
                        .authenticationEntryPoint((request, response, exception) -> {
                            response.setStatus(HttpStatus.UNAUTHORIZED.value());
                            response.setContentType("application/problem+json");
                            response.getWriter().write("{\"type\":\"about:blank\",\"title\":\"Unauthorized\",\"status\":401,\"detail\":\"Authentication is required.\",\"code\":\"UNAUTHORIZED\"}");
                        })
                        .accessDeniedHandler((request, response, exception) -> {
                            response.setStatus(HttpStatus.FORBIDDEN.value());
                            response.setContentType("application/problem+json");
                            var authentication = org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
                            var state = request.getAttribute(AccountAccessFilter.ACCOUNT_STATE_ATTRIBUTE);
                            boolean passwordChangeRequired = Boolean.TRUE.equals(request.getAttribute("IPGUARD_PASSWORD_CHANGE_REQUIRED"))
                                    || state instanceof AccountAccessFilter.AccountState accountState && accountState.mustChangePassword()
                                    || (state == null && authentication != null && authentication.isAuthenticated()
                                    && !"anonymousUser".equals(authentication.getName())
                                    && Boolean.TRUE.equals(jdbc.query("SELECT must_change_password FROM app_user WHERE email=? AND account_status='ACTIVE'",
                                    rs -> rs.next() && rs.getBoolean(1), authentication.getName())));
                            if (passwordChangeRequired) {
                                response.setContentType("application/json");
                                response.getWriter().write("{\"error\":\"PASSWORD_CHANGE_REQUIRED\",\"code\":\"PASSWORD_CHANGE_REQUIRED\"}");
                            } else {
                                response.getWriter().write("{\"type\":\"about:blank\",\"title\":\"Forbidden\",\"status\":403,\"detail\":\"The request is not permitted.\",\"code\":\"FORBIDDEN\"}");
                            }
                        }))
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.IF_REQUIRED)
                        .sessionFixation(f -> f.changeSessionId()))
                .requestCache(c -> c.disable())
                .logout(l -> l.disable()).httpBasic(b -> b.disable()).formLogin(f -> f.disable());
        http.addFilterAfter(new CsrfCookieMaterializer(), org.springframework.security.web.csrf.CsrfFilter.class);
        http.addFilterAfter(new AccountAccessFilter(jdbc), org.springframework.security.web.context.SecurityContextHolderFilter.class);
        return http.build();
    }

    static class CsrfCookieMaterializer extends OncePerRequestFilter {
        @Override protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
                throws ServletException, IOException {
            Object token = req.getAttribute(CsrfToken.class.getName());
            if (token instanceof CsrfToken csrf) csrf.getToken();
            chain.doFilter(req, res);
        }
    }

    static final class SpaCsrfTokenRequestHandler implements CsrfTokenRequestHandler {
        private final CsrfTokenRequestHandler plain = new CsrfTokenRequestAttributeHandler();
        private final CsrfTokenRequestHandler xor = new XorCsrfTokenRequestAttributeHandler();

        @Override
        public void handle(HttpServletRequest request, HttpServletResponse response, java.util.function.Supplier<CsrfToken> csrfToken) {
            xor.handle(request, response, csrfToken);
            csrfToken.get();
        }

        @Override
        public String resolveCsrfTokenValue(HttpServletRequest request, CsrfToken csrfToken) {
            String header = request.getHeader(csrfToken.getHeaderName());
            return StringUtils.hasText(header)
                    ? plain.resolveCsrfTokenValue(request, csrfToken)
                    : xor.resolveCsrfTokenValue(request, csrfToken);
        }
    }
}
