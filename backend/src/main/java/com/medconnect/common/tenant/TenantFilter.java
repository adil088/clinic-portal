package com.medconnect.common.tenant;

import com.medconnect.common.security.CurrentUser;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/** Runs right after JWT authentication. Not a bean, so it is only registered in the security chain. */
public class TenantFilter extends OncePerRequestFilter {
    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        TenantContext.set(CurrentUser.optionalClinicId().orElse(null));
        try {
            chain.doFilter(request, response);
        } finally {
            TenantContext.set(null);
        }
    }
}
