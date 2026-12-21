package com.alok.home.audit.config;

import jakarta.servlet.DispatcherType;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
public class SecurityConfig {

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        return http
                .csrf(AbstractHttpConfigurer::disable)
                .authorizeHttpRequests(auth -> auth
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers(request -> "/home/audit/events".equals(request.getRequestURI())
                                || "/events".equals(request.getRequestURI())
                                || "/events".equals(request.getServletPath())).permitAll()
                        .requestMatchers("/actuator/health/**", "/home/audit/actuator/health/**").permitAll()
                        .anyRequest().denyAll())
                .build();
    }
}