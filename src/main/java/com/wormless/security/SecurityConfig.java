package com.wormless.security;

import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.http.HttpMethod;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthenticationFilter;
    private final String frontendOrigin;

    public SecurityConfig(
            JwtAuthenticationFilter jwtAuthenticationFilter,
            @Value("${wormless.security.cors.frontend-origin}") String frontendOrigin) {
        this.jwtAuthenticationFilter = jwtAuthenticationFilter;
        this.frontendOrigin = frontendOrigin;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .csrf(AbstractHttpConfigurer::disable)
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/auth/**").permitAll()
                        .requestMatchers(HttpMethod.POST, "/sandbox/analises").permitAll()
                        .requestMatchers(HttpMethod.POST, "/sandbox/repositorio/triagem").permitAll()
                        // Pipelines de CI chamam o deep-scan sem login; com token, o dono é gravado
                        .requestMatchers(HttpMethod.POST, "/sandbox/repositorio/deep-scan").permitAll()
                        .requestMatchers(HttpMethod.POST, "/dependencias/scan").permitAll()
                        .requestMatchers("/sandbox/**")
                        .hasAnyRole(Role.CLIENT.name(), Role.SOC_ANALYST.name(), Role.SOC_ADMIN.name())
                        .requestMatchers("/soc/**")
                        .hasAnyRole(Role.SOC_ANALYST.name(), Role.SOC_ADMIN.name())
                        .requestMatchers("/admin/**").hasRole(Role.SOC_ADMIN.name())
                        .requestMatchers("/me/**")
                        .hasAnyRole(Role.CLIENT.name(), Role.SOC_ANALYST.name(), Role.SOC_ADMIN.name())
                        .requestMatchers("/relatorios/**").hasAnyRole(Role.SOC_ANALYST.name(), Role.SOC_ADMIN.name())
                        .requestMatchers("/analises/**", "/arquivos/**")
                        .hasAnyRole(Role.SOC_ANALYST.name(), Role.SOC_ADMIN.name())
                        .anyRequest().authenticated())
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOrigins(List.of(frontendOrigin));
        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        configuration.setAllowedHeaders(List.of("Authorization", "Content-Type"));
        configuration.setAllowCredentials(true);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }
}
