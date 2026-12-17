package com.javatechie.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/** All application routes are internal operator tools; there is no customer account model. */
@Component
public class SupportAccessFilter extends OncePerRequestFilter {
    private final SupportCredentials credentials;

    public SupportAccessFilter(SupportCredentials credentials) {
        this.credentials = credentials;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        response.setHeader("Cache-Control", "no-store");
        String authorization = request.getHeader("Authorization");
        if (authorization != null && authorization.startsWith("Bearer ")) {
            String token = authorization.substring(7);
            boolean approver = credentials.isApprover(token);
            boolean operator = credentials.isOperator(token);
            if (approver || operator) {
                request.setAttribute("refundApprover", approver);
                chain.doFilter(request, response);
                return;
            }
        }
        response.setHeader("WWW-Authenticate", "Bearer");
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
    }
}
