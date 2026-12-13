package com.pulseroute.infrastructure.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class CorrelationIdFilter extends OncePerRequestFilter {

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        String incoming = request.getHeader(CorrelationIdHolder.HEADER_NAME);
        CorrelationIdHolder.set(incoming);
        String active = CorrelationIdHolder.getOrGenerate();
        response.setHeader(CorrelationIdHolder.HEADER_NAME, active);
        try {
            filterChain.doFilter(request, response);
        } finally {
            if (!response.containsHeader(CorrelationIdHolder.HEADER_NAME)) {
                response.setHeader(CorrelationIdHolder.HEADER_NAME, active);
            }
            CorrelationIdHolder.clear();
        }
    }
}
