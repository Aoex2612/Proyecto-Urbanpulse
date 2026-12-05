package org.bulbaseros.externaldata.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Filtro de seguridad interna del microservicio.
 *
 * <p>Exige la cabecera {@code X-Internal-Api-Key} cuando la propiedad
 * {@code external-data.internal-api-key} tiene valor. Si está vacía, el filtro
 * queda desactivado para permitir el arranque local. Los endpoints de Actuator
 * de salud e información quedan excluidos.</p>
 */
@Component
public class InternalApiKeyFilter extends OncePerRequestFilter {

    /** Cabecera compartida con el Backend principal. */
    public static final String HEADER = "X-Internal-Api-Key";

    private final String apiKey;

    /**
     * Construye el filtro con la clave interna configurada.
     *
     * @param apiKey clave interna; vacía desactiva el filtro
     */
    public InternalApiKeyFilter(
            @Value("${external-data.internal-api-key:}") String apiKey) {
        this.apiKey = apiKey;
    }

    /**
     * Excluye Actuator de salud e información y desactiva el filtro sin clave.
     *
     * @param request petición entrante
     * @return {@code true} si la petición no requiere la cabecera interna
     */
    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI();
        return apiKey.isBlank()
                || path.startsWith("/actuator/health")
                || path.startsWith("/actuator/info");
    }

    /**
     * Comprueba la cabecera interna y responde {@code 401} si no coincide.
     *
     * @param request     petición entrante
     * @param response    respuesta saliente
     * @param filterChain cadena de filtros
     * @throws ServletException si falla la cadena de filtros
     * @throws IOException      si falla la escritura de la respuesta
     */
    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {
        if (apiKey.equals(request.getHeader(HEADER))) {
            filterChain.doFilter(request, response);
            return;
        }
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.getWriter().write("{\"error\":\"unauthorized\"}");
    }
}
