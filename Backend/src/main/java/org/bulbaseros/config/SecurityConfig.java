package org.bulbaseros.config;

import org.bulbaseros.security.CustomAccessDeniedHandler;
import org.bulbaseros.security.JwtAuthenticationEntryPoint;
import org.bulbaseros.security.JwtAuthenticationFilter;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.Arrays;
import java.util.List;

/**
 * Configuración central de seguridad de la aplicación UrbanPulse utilizando Spring Security.
 *
 * <p>Esta clase define la cadena de filtros de seguridad HTTP sin estado (stateless),
 * la política de protección CSRF deshabilitada para APIs REST desacopladas,
 * las reglas de autorización de rutas públicas y protegidas con RBAC (Role-Based Access Control),
 * la gestión centralizada de excepciones de seguridad (401 Unauthorized y 403 Forbidden),
 * la integración perimetral del filtro {@link JwtAuthenticationFilter} antes de
 * {@link UsernamePasswordAuthenticationFilter}, la configuración CORS para permitir la
 * integración con el cliente frontend y el codificador de contraseñas mediante BCrypt.</p>
 *
 * @author UrbanPulse Team
 * @version 1.4
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    /** Orígenes CORS permitidos por defecto en desarrollo local. */
    public static final String DEFAULT_ALLOWED_ORIGINS = "http://localhost:5173";

    private final JwtAuthenticationFilter jwtAuthenticationFilter;
    private final JwtAuthenticationEntryPoint jwtAuthenticationEntryPoint;
    private final CustomAccessDeniedHandler customAccessDeniedHandler;
    private final String allowedOrigins;

    /**
     * Constructor por defecto de la clase de configuración de seguridad.
     * <p>Inicializa las dependencias de seguridad con instancias predeterminadas y los orígenes
     * CORS de desarrollo para permitir instanciación directa en contextos desacoplados de prueba.</p>
     */
    public SecurityConfig() {
        this(null, null, null, DEFAULT_ALLOWED_ORIGINS);
    }

    /**
     * Constructor sobrecargado con dependencias de seguridad y orígenes CORS por defecto.
     *
     * @param jwtAuthenticationFilter     filtro perimetral para inspección y validación de tokens JWT.
     * @param jwtAuthenticationEntryPoint manejador de respuestas estructuradas para errores 401 Unauthorized.
     * @param customAccessDeniedHandler   manejador de respuestas estructuradas para errores 403 Forbidden.
     */
    public SecurityConfig(
            JwtAuthenticationFilter jwtAuthenticationFilter,
            JwtAuthenticationEntryPoint jwtAuthenticationEntryPoint,
            CustomAccessDeniedHandler customAccessDeniedHandler) {
        this(jwtAuthenticationFilter, jwtAuthenticationEntryPoint, customAccessDeniedHandler, DEFAULT_ALLOWED_ORIGINS);
    }

    /**
     * Constructor principal con inyección de dependencias para los componentes de autenticación,
     * autorización, manejo de excepciones de seguridad y orígenes CORS configurables.
     *
     * @param jwtAuthenticationFilter    filtro perimetral para inspección y validación de tokens JWT.
     * @param jwtAuthenticationEntryPoint manejador de respuestas estructuradas para errores 401 Unauthorized.
     * @param customAccessDeniedHandler   manejador de respuestas estructuradas para errores 403 Forbidden.
     * @param allowedOrigins              lista de orígenes CORS permitidos separada por comas.
     */
    @Autowired
    public SecurityConfig(
            @Autowired(required = false) JwtAuthenticationFilter jwtAuthenticationFilter,
            @Autowired(required = false) JwtAuthenticationEntryPoint jwtAuthenticationEntryPoint,
            @Autowired(required = false) CustomAccessDeniedHandler customAccessDeniedHandler,
            @Value("${cors.allowed-origins:" + DEFAULT_ALLOWED_ORIGINS + "}") String allowedOrigins) {
        this.jwtAuthenticationFilter = (jwtAuthenticationFilter != null)
                ? jwtAuthenticationFilter
                : new JwtAuthenticationFilter();
        this.jwtAuthenticationEntryPoint = (jwtAuthenticationEntryPoint != null)
                ? jwtAuthenticationEntryPoint
                : new JwtAuthenticationEntryPoint();
        this.customAccessDeniedHandler = (customAccessDeniedHandler != null)
                ? customAccessDeniedHandler
                : new CustomAccessDeniedHandler();
        this.allowedOrigins = (allowedOrigins != null && !allowedOrigins.isBlank())
                ? allowedOrigins
                : DEFAULT_ALLOWED_ORIGINS;
    }

    /**
     * Configura la cadena de filtros de seguridad HTTP (SecurityFilterChain).
     *
     * <p>Aplica una arquitectura sin estado (stateless), desactiva CSRF, asocia la configuración
     * de CORS y define las siguientes reglas de autorización:</p>
     * <ul>
     *   <li>Rutas públicas {@code /api/auth/**} y {@code /h2-console/**}: permitidas sin autenticación ({@code permitAll()}).</li>
     *   <li>Endpoints de observabilidad {@code /actuator/health}, {@code /actuator/info} y {@code /actuator/prometheus}: permitidos sin autenticación para sondas y scraping de Prometheus.</li>
     *   <li>Consulta cronológica de auditoría {@code GET /api/incidents/{id}/history}: restringida a usuarios con rol {@code ADMIN}.</li>
     *   <li>Operaciones de triaje y estado {@code PATCH /api/incidents/{id}/status}: restringidas a usuarios con rol {@code OPERATOR} o {@code ADMIN}.</li>
     *   <li>Seguimiento de avisos propios {@code GET /api/incidents/my-incidents} y geocodificación inversa {@code GET /api/incidents/geocode/reverse}: requieren autenticación ({@code authenticated()}).</li>
     *   <li>Módulo de analítica urbana y reportes {@code /api/analytics/**}: restringido a usuarios con rol {@code ANALYST}, {@code ADMIN} u {@code OPERATOR}.</li>
     *   <li>Dashboard operativo v2 {@code /api/v2/dashboard/operational/**}: restringido a usuarios con rol {@code OPERATOR}, {@code TECHNICIAN} o {@code ADMIN}.</li>
     *   <li>Rutas de departamentos {@code /api/departments/**}: requieren autenticación previa ({@code authenticated()}).</li>
     *   <li>Rutas de notificaciones in-app {@code /api/notifications/**}: requieren autenticación previa ({@code authenticated()}).</li>
     *   <li>Rutas generales de incidencias {@code /api/incidents/**}: requiere autenticación previa ({@code authenticated()}).</li>
     *   <li>Cualquier otra petición: requiere autenticación previa ({@code authenticated()}).</li>
     * </ul>
     * <p>Asimismo, asocia {@link JwtAuthenticationEntryPoint} para el manejo de fallos 401,
     * {@link CustomAccessDeniedHandler} para denegaciones de acceso 403, e inserta
     * {@link JwtAuthenticationFilter} antes de {@link UsernamePasswordAuthenticationFilter}.</p>
     *
     * @param http instancia de {@link HttpSecurity} para configurar la seguridad web.
     * @return la cadena de filtros de seguridad construida {@link SecurityFilterChain}.
     * @throws Exception si ocurre un error durante la configuración de seguridad HTTP.
     */
    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .csrf(AbstractHttpConfigurer::disable)
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint(jwtAuthenticationEntryPoint)
                        .accessDeniedHandler(customAccessDeniedHandler)
                )
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                        .requestMatchers("/api/auth/**", "/api/v1/auth/**", "/api/v2/auth/**", "/h2-console/**", "/uploads/**").permitAll()
                        .requestMatchers("/actuator/health", "/actuator/health/**", "/actuator/info", "/actuator/prometheus").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/incidents/*/history", "/api/v1/incidents/*/history", "/api/v2/incidents/*/history").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.PATCH, "/api/incidents/*/status", "/api/v1/incidents/*/status", "/api/v2/incidents/*/status").hasAnyRole("OPERATOR", "ADMIN")
                        .requestMatchers(HttpMethod.POST, "/api/incidents/*/assets/*/confirm", "/api/v1/incidents/*/assets/*/confirm", "/api/v2/incidents/*/assets/*/confirm").hasAnyRole("OPERATOR", "ADMIN")
                        .requestMatchers(HttpMethod.DELETE, "/api/incidents/*/assets/*", "/api/v1/incidents/*/assets/*", "/api/v2/incidents/*/assets/*").hasAnyRole("OPERATOR", "ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/v2/incidents/*/reports", "/api/v1/incidents/*/reports").hasAnyRole("OPERATOR", "ADMIN")
                        .requestMatchers(HttpMethod.POST, "/api/v2/incidents/*/reports/*/confirm", "/api/v1/incidents/*/reports/*/confirm").hasAnyRole("OPERATOR", "ADMIN")
                        .requestMatchers(HttpMethod.POST, "/api/v2/incidents/*/reports/*/unlink", "/api/v1/incidents/*/reports/*/unlink").hasAnyRole("OPERATOR", "ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/incidents/my-incidents", "/api/v1/incidents/my-incidents", "/api/v2/incidents/my-incidents").authenticated()
                        .requestMatchers(HttpMethod.GET, "/api/incidents/geocode/reverse", "/api/v1/incidents/geocode/reverse", "/api/v2/incidents/geocode/reverse").authenticated()
                        .requestMatchers("/api/analytics/**", "/api/v1/analytics/**", "/api/v2/analytics/**").hasAnyRole("ANALYST", "ADMIN", "OPERATOR")
                        .requestMatchers("/api/v2/dashboard/operational/**").hasAnyRole("OPERATOR", "TECHNICIAN", "ADMIN")
                        .requestMatchers("/api/departments/**", "/api/v1/departments/**", "/api/v2/departments/**").authenticated()
                        .requestMatchers("/api/notifications/**", "/api/v1/notifications/**", "/api/v2/notifications/**").authenticated()
                        .requestMatchers("/api/incidents/**", "/api/v1/incidents/**", "/api/v2/incidents/**")
                                .access((authentication, context) -> {
                                    var currentAuth = authentication.get();
                                    boolean isAuthenticated = currentAuth != null && currentAuth.isAuthenticated()
                                            && !(currentAuth instanceof org.springframework.security.authentication.AnonymousAuthenticationToken);
                                    if (!isAuthenticated) {
                                        return new org.springframework.security.authorization.AuthorizationDecision(false);
                                    }
                                    boolean isAuditor = currentAuth.getAuthorities().stream()
                                            .anyMatch(a -> "ROLE_AUDITOR".equals(a.getAuthority()));
                                    String method = context.getRequest().getMethod();
                                    if (isAuditor && !HttpMethod.GET.matches(method) && !HttpMethod.HEAD.matches(method) && !HttpMethod.OPTIONS.matches(method)) {
                                        return new org.springframework.security.authorization.AuthorizationDecision(false);
                                    }
                                    return new org.springframework.security.authorization.AuthorizationDecision(true);
                                })
                        .anyRequest().authenticated()
                )
                .headers(headers -> headers.frameOptions(frame -> frame.sameOrigin()))
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    /**
     * Define la configuración de CORS (Cross-Origin Resource Sharing) permitiendo peticiones
     * desde los orígenes configurados mediante {@code cors.allowed-origins}.
     *
     * <p>La propiedad admite una lista de orígenes separada por comas; si está vacía se utiliza
     * {@code http://localhost:5173} por defecto. Permite los métodos HTTP GET, POST, PUT, PATCH,
     * DELETE y OPTIONS, y las cabeceras requeridas como {@code Authorization} y {@code Content-Type}.</p>
     *
     * @return fuente de configuración CORS basada en URLs {@link CorsConfigurationSource}.
     */
    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOrigins(parseAllowedOrigins());
        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        configuration.setAllowedHeaders(List.of("Authorization", "Content-Type", "Accept", "X-Requested-With", "Origin", "Access-Control-Request-Method", "Access-Control-Request-Headers"));
        configuration.setExposedHeaders(List.of("Authorization", "Content-Type"));
        configuration.setAllowCredentials(true);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }

    /**
     * Parsea la lista de orígenes CORS permitidos separada por comas, eliminando espacios en blanco.
     *
     * @return lista de orígenes válidos o la lista con el origen por defecto si no hay ninguno.
     */
    private List<String> parseAllowedOrigins() {
        List<String> origins = Arrays.stream(allowedOrigins.split(","))
                .map(String::trim)
                .filter(origin -> !origin.isEmpty())
                .toList();
        return origins.isEmpty() ? List.of(DEFAULT_ALLOWED_ORIGINS) : origins;
    }

    /**
     * Proporciona el codificador de contraseñas para hashing seguro mediante BCrypt.
     *
     * @return instancia de {@link PasswordEncoder} configurada con {@link BCryptPasswordEncoder}.
     */
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    /**
     * Obtiene el filtro de autenticación JWT registrado en la configuración.
     *
     * @return instancia de {@link JwtAuthenticationFilter}.
     */
    public JwtAuthenticationFilter getJwtAuthenticationFilter() {
        return jwtAuthenticationFilter;
    }

    /**
     * Obtiene el manejador de punto de entrada para excepciones de autenticación (401).
     *
     * @return instancia de {@link JwtAuthenticationEntryPoint}.
     */
    public JwtAuthenticationEntryPoint getJwtAuthenticationEntryPoint() {
        return jwtAuthenticationEntryPoint;
    }

    /**
     * Obtiene el manejador de acceso denegado para excepciones de autorización (403).
     *
     * @return instancia de {@link CustomAccessDeniedHandler}.
     */
    public CustomAccessDeniedHandler getCustomAccessDeniedHandler() {
        return customAccessDeniedHandler;
    }
}
