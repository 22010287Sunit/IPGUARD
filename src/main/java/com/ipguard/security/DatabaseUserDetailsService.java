package com.ipguard.security;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.userdetails.*;
import org.springframework.stereotype.Service;
import java.util.*;

@Service
public class DatabaseUserDetailsService implements UserDetailsService {
    private final JdbcTemplate jdbc;
    public DatabaseUserDetailsService(JdbcTemplate jdbc) { this.jdbc = jdbc; }
    @Override public UserDetails loadUserByUsername(String email) {
        var users = jdbc.query("SELECT user_id,email,password_hash,display_name,account_status FROM app_user WHERE email=?",
                (rs,n) -> new org.springframework.security.core.userdetails.User(rs.getString("email"), rs.getString("password_hash"),
                        rs.getString("account_status").equals("ACTIVE"), true, true, true, authorities(rs.getLong("user_id"))), email);
        if (users.isEmpty()) throw new UsernameNotFoundException("Invalid email or password");
        return users.getFirst();
    }
    private List<org.springframework.security.core.GrantedAuthority> authorities(long id) {
        return jdbc.query("SELECT DISTINCT p.permission_key FROM user_role_assignment a JOIN role_permission rp ON rp.role_id=a.role_id JOIN permission p ON p.permission_id=rp.permission_id WHERE a.user_id=? AND a.scope_type='GLOBAL' AND (a.expires_at IS NULL OR a.expires_at>UTC_TIMESTAMP(6))",
                (rs,n) -> new org.springframework.security.core.authority.SimpleGrantedAuthority(rs.getString(1)), id);
    }
}
