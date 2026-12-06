package com.ipguard.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import java.time.Duration;
import java.util.*;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final JdbcTemplate jdbc;
    private final PasswordEncoder passwordEncoder;
    private final DatabaseUserDetailsService users;
    public AuthController(JdbcTemplate jdbc, PasswordEncoder passwordEncoder, DatabaseUserDetailsService users) {
        this.jdbc=jdbc; this.passwordEncoder=passwordEncoder; this.users=users;
    }

    public record LoginRequest(String email, String password) {}
    public record Me(long userId, String displayName, List<String> roles) {}
    private record Account(long id, String hash, String name, String status) {}

    @PostMapping("/login") @Transactional
    public ResponseEntity<?> login(@RequestBody LoginRequest request, HttpServletRequest req, HttpServletResponse res) {
        String email=request == null || request.email()==null ? "" : request.email();
        String raw=request == null || request.password()==null ? "" : request.password();
        var accounts=jdbc.query("SELECT user_id,password_hash,display_name,account_status FROM app_user WHERE email=?",
                (r,n)->new Account(r.getLong(1),r.getString(2),r.getString(3),r.getString(4)),email);
        Account account=accounts.isEmpty()?null:accounts.getFirst();
        boolean valid=account!=null && "ACTIVE".equals(account.status()) && passwordEncoder.matches(raw,account.hash());
        if(!valid) {
            jdbc.update("INSERT INTO audit_event(actor_user_id,entity_type,entity_id,action,occurred_at,reason) VALUES (?, 'app_user', ?, 'LOGIN_FAILURE', UTC_TIMESTAMP(6), 'Invalid credentials')",
                    account==null?null:account.id(),account==null?0L:account.id());
            return ResponseEntity.status(401).body(Map.of("error","Invalid email or password"));
        }
        long id=account.id();
        jdbc.update("UPDATE app_user SET last_login_at=UTC_TIMESTAMP(6) WHERE user_id=?",id);
        jdbc.update("INSERT INTO audit_event(actor_user_id,entity_type,entity_id,action,occurred_at) VALUES (?, 'app_user', ?, 'LOGIN_SUCCESS', UTC_TIMESTAMP(6))",id,id);
        var principal=users.loadUserByUsername(email);
        Authentication auth=new UsernamePasswordAuthenticationToken(principal,null,principal.getAuthorities());
        SecurityContext context=SecurityContextHolder.createEmptyContext(); context.setAuthentication(auth);
        SecurityContextHolder.setContext(context);
        req.getSession(true);
        req.changeSessionId();
        new HttpSessionSecurityContextRepository().saveContext(context,req,res);
        res.addHeader(HttpHeaders.SET_COOKIE, ResponseCookie.from("JSESSIONID",req.getSession(false).getId())
                .path("/").httpOnly(true).secure(req.isSecure()).sameSite("Lax").build().toString());
        clearCookie(res,"XSRF-TOKEN",req.isSecure());
        return ResponseEntity.ok(new Me(id,account.name(),roleNames(id)));
    }

    @PostMapping("/logout") @Transactional
    public ResponseEntity<Void> logout(Authentication auth,HttpServletRequest req,HttpServletResponse res) {
        if(auth!=null && auth.isAuthenticated()) {
            Long id=jdbc.queryForObject("SELECT user_id FROM app_user WHERE email=?",Long.class,auth.getName());
            jdbc.update("INSERT INTO audit_event(actor_user_id,entity_type,entity_id,action,occurred_at) VALUES (?, 'app_user', ?, 'LOGOUT', UTC_TIMESTAMP(6))",id,id);
        }
        var session=req.getSession(false);
        if(session!=null) session.invalidate();
        SecurityContextHolder.clearContext();
        clearCookie(res,"JSESSIONID",req.isSecure());
        clearCookie(res,"XSRF-TOKEN",req.isSecure());
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/me") public Me me(Authentication auth) {
        long id=jdbc.queryForObject("SELECT user_id FROM app_user WHERE email=?",Long.class,auth.getName());
        String name=jdbc.queryForObject("SELECT display_name FROM app_user WHERE user_id=?",String.class,id);
        return new Me(id,name,roleNames(id));
    }
    private List<String> roleNames(long id) {
        return jdbc.queryForList("SELECT DISTINCT r.role_key FROM user_role_assignment a JOIN role r ON r.role_id=a.role_id WHERE a.user_id=? AND a.scope_type='GLOBAL' AND (a.expires_at IS NULL OR a.expires_at>UTC_TIMESTAMP(6)) ORDER BY r.role_key",String.class,id);
    }
    private void clearCookie(HttpServletResponse response,String name,boolean secure) {
        response.addHeader(HttpHeaders.SET_COOKIE, ResponseCookie.from(name,"").path("/").httpOnly(name.equals("JSESSIONID"))
                .secure(secure).sameSite("Lax").maxAge(Duration.ZERO).build().toString());
    }
}
