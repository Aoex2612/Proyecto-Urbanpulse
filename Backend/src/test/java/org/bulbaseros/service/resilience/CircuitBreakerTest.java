package org.bulbaseros.service.resilience;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("CircuitBreaker - Pruebas Unitarias de Resiliencia y Transiciones de Estado")
class CircuitBreakerTest {

    private CircuitBreaker circuitBreaker;

    @BeforeEach
    void setUp() {
        // Ventana de 10 peticiones, 50% umbral de fallo (>= 5 fallos en 10), 100 ms de cooldown para tests rápidos
        circuitBreaker = new CircuitBreaker(10, 0.50, 100L);
    }

    @Test
    @DisplayName("Debe iniciar en estado CLOSED y permitir la ejecución")
    void shouldStartInClosedStateAndAllowExecution() {
        assertEquals(CircuitState.CLOSED, circuitBreaker.getState());
        assertTrue(circuitBreaker.allowExecution());
        assertFalse(circuitBreaker.isOpen());
    }

    @Test
    @DisplayName("Debe mantenerse en CLOSED si los fallos no alcanzan el umbral del 50%")
    void shouldRemainClosedWhenFailuresDoNotExceedThreshold() {
        // 4 fallos y 6 éxitos en una ventana de 10 (40% < 50%)
        for (int i = 0; i < 4; i++) {
            circuitBreaker.recordFailure();
        }
        for (int i = 0; i < 6; i++) {
            circuitBreaker.recordSuccess();
        }

        assertEquals(CircuitState.CLOSED, circuitBreaker.getState());
        assertTrue(circuitBreaker.allowExecution());
        assertFalse(circuitBreaker.isOpen());
    }

    @Test
    @DisplayName("Debe transicionar a OPEN cuando se alcanza el 50% de fallos en la ventana de 10")
    void shouldTransitionToOpenWhenFailureThresholdReached() {
        // 5 fallos y 5 éxitos en 10 peticiones -> 50% de fallos
        for (int i = 0; i < 5; i++) {
            circuitBreaker.recordFailure();
        }
        for (int i = 0; i < 5; i++) {
            circuitBreaker.recordSuccess();
        }

        // Si se registraron 5 fallos y 5 éxitos en 10 peticiones, al registrar el décimo evento se evalúa la ventana:
        // Dependiendo del orden, si los 5 fallos quedan en la ventana deslizante al llegar al tamaño 10:
        // Verifiquemos con 5 éxitos primero y luego 5 fallos:
        circuitBreaker.reset();
        for (int i = 0; i < 5; i++) {
            circuitBreaker.recordSuccess();
        }
        for (int i = 0; i < 5; i++) {
            circuitBreaker.recordFailure();
        }

        assertEquals(CircuitState.OPEN, circuitBreaker.getState());
        assertFalse(circuitBreaker.allowExecution());
        assertTrue(circuitBreaker.isOpen());
    }

    @Test
    @DisplayName("Debe rechazar ejecuciones mientras esté en estado OPEN")
    void shouldRejectExecutionsWhileOpen() {
        // Abrir circuito con 10 fallos
        for (int i = 0; i < 10; i++) {
            circuitBreaker.recordFailure();
        }

        assertEquals(CircuitState.OPEN, circuitBreaker.getState());
        assertFalse(circuitBreaker.allowExecution());
        assertTrue(circuitBreaker.isOpen());
    }

    @Test
    @DisplayName("Debe transicionar a HALF_OPEN una vez transcurrido el tiempo de cooldown")
    void shouldTransitionToHalfOpenAfterCooldownExpires() throws InterruptedException {
        // Abrir el circuito
        for (int i = 0; i < 10; i++) {
            circuitBreaker.recordFailure();
        }
        assertEquals(CircuitState.OPEN, circuitBreaker.getState());

        // Esperar a que expire el cooldown de 100 ms
        Thread.sleep(150L);

        // Al evaluar el estado o permitir ejecución, transiciona a HALF_OPEN
        assertTrue(circuitBreaker.allowExecution());
        assertEquals(CircuitState.HALF_OPEN, circuitBreaker.getState());
        assertFalse(circuitBreaker.isOpen());
    }

    @Test
    @DisplayName("Debe recuperarse a CLOSED tras un éxito en estado HALF_OPEN")
    void shouldRecoverToClosedAfterSuccessInHalfOpen() throws InterruptedException {
        // Abrir el circuito
        for (int i = 0; i < 10; i++) {
            circuitBreaker.recordFailure();
        }

        // Esperar cooldown
        Thread.sleep(150L);
        assertTrue(circuitBreaker.allowExecution());
        assertEquals(CircuitState.HALF_OPEN, circuitBreaker.getState());

        // Registrar éxito en HALF_OPEN
        circuitBreaker.recordSuccess();

        // Debe volver a CLOSED
        assertEquals(CircuitState.CLOSED, circuitBreaker.getState());
        assertTrue(circuitBreaker.allowExecution());
    }

    @Test
    @DisplayName("Debe reabrir a OPEN tras un fallo en estado HALF_OPEN")
    void shouldReopenAfterFailureInHalfOpen() throws InterruptedException {
        // Abrir el circuito
        for (int i = 0; i < 10; i++) {
            circuitBreaker.recordFailure();
        }

        // Esperar cooldown
        Thread.sleep(150L);
        assertTrue(circuitBreaker.allowExecution());
        assertEquals(CircuitState.HALF_OPEN, circuitBreaker.getState());

        // Registrar fallo en HALF_OPEN
        circuitBreaker.recordFailure();

        // Debe volver de inmediato a OPEN
        assertEquals(CircuitState.OPEN, circuitBreaker.getState());
        assertFalse(circuitBreaker.allowExecution());
        assertTrue(circuitBreaker.isOpen());
    }

    @Test
    @DisplayName("Debe permitir resetear el estado manualmente a CLOSED")
    void shouldResetToClosedStateManually() {
        for (int i = 0; i < 10; i++) {
            circuitBreaker.recordFailure();
        }
        assertEquals(CircuitState.OPEN, circuitBreaker.getState());

        circuitBreaker.reset();

        assertEquals(CircuitState.CLOSED, circuitBreaker.getState());
        assertTrue(circuitBreaker.allowExecution());
    }

    @Test
    @DisplayName("Debe validar los parámetros de configuración en el constructor")
    void shouldValidateConstructorParameters() {
        assertThrows(IllegalArgumentException.class, () -> new CircuitBreaker(0, 0.5, 1000));
        assertThrows(IllegalArgumentException.class, () -> new CircuitBreaker(-1, 0.5, 1000));
        assertThrows(IllegalArgumentException.class, () -> new CircuitBreaker(10, 0.0, 1000));
        assertThrows(IllegalArgumentException.class, () -> new CircuitBreaker(10, 1.5, 1000));
        assertThrows(IllegalArgumentException.class, () -> new CircuitBreaker(10, 0.5, -1));
        assertThrows(IllegalArgumentException.class, () -> new CircuitBreaker("dep", 0, 0.5, 1000, new SimpleMeterRegistry()));
        assertThrows(IllegalArgumentException.class, () -> new CircuitBreaker("dep", 10, 0.0, 1000, new SimpleMeterRegistry()));
        assertThrows(IllegalArgumentException.class, () -> new CircuitBreaker("dep", 10, 0.5, -10, new SimpleMeterRegistry()));
    }

    @Test
    @DisplayName("No debe abrir el circuito si la ventana deslizante está incompleta (< 10 llamadas)")
    void shouldRemainClosedWhenWindowIsIncomplete() {
        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        CircuitBreaker cb = new CircuitBreaker("weather", 10, 0.50, 100L, registry);

        // 9 fallos consecutivos (< 10) no alcanzan el tamaño mínimo de ventana
        for (int i = 0; i < 9; i++) {
            cb.recordFailure();
        }

        assertEquals(CircuitState.CLOSED, cb.getState());
        assertTrue(cb.allowExecution());
        assertEquals(0.0, stateGaugeValue(registry, "weather"));
        assertEquals(1.0, failureRateGaugeValue(registry, "weather"), 0.0001);
        assertEquals(9.0, callsCounterValue(registry, "weather", "failure"));
    }

    @Test
    @DisplayName("Debe exponer métricas Micrometer de estado, llamadas y tasa de fallos con tag dependency")
    void shouldExposeMicrometerMetricsAcrossStateTransitions() throws InterruptedException {
        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        CircuitBreaker cb = new CircuitBreaker("cloudinary", 10, 0.50, 100L, registry);

        assertEquals("cloudinary", cb.getName());
        assertEquals(0.0, stateGaugeValue(registry, "cloudinary"));
        assertEquals(0.0, failureRateGaugeValue(registry, "cloudinary"));

        // 5 éxitos y 5 fallos -> 50% en ventana de 10 -> OPEN
        for (int i = 0; i < 5; i++) {
            cb.recordSuccess();
        }
        assertEquals(0.0, failureRateGaugeValue(registry, "cloudinary"));
        for (int i = 0; i < 5; i++) {
            cb.recordFailure();
        }

        assertEquals(CircuitState.OPEN, cb.getState());
        assertEquals(1.0, stateGaugeValue(registry, "cloudinary"));
        assertFalse(cb.allowExecution());
        assertEquals(1.0, callsCounterValue(registry, "cloudinary", "rejected"));
        assertEquals(5.0, callsCounterValue(registry, "cloudinary", "success"));
        assertEquals(5.0, callsCounterValue(registry, "cloudinary", "failure"));

        // Esperar cooldown -> HALF_OPEN (2.0)
        Thread.sleep(150L);
        assertEquals(CircuitState.HALF_OPEN, cb.getState());
        assertEquals(2.0, stateGaugeValue(registry, "cloudinary"));

        // Éxito en HALF_OPEN -> CLOSED (0.0)
        cb.recordSuccess();
        assertEquals(CircuitState.CLOSED, cb.getState());
        assertEquals(0.0, stateGaugeValue(registry, "cloudinary"));
        assertEquals(6.0, callsCounterValue(registry, "cloudinary", "success"));
    }

    @Test
    @DisplayName("Debe mantener métricas aisladas cuando existen múltiples circuitos con distinto dependency")
    void shouldIsolateMetricsBetweenDependencies() {
        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        CircuitBreaker weatherCb = new CircuitBreaker("weather", 2, 0.50, 60_000L, registry);
        CircuitBreaker trafficCb = new CircuitBreaker("malaga-open-data", 2, 0.50, 60_000L, registry);

        weatherCb.recordFailure();
        weatherCb.recordFailure();

        assertEquals(1.0, stateGaugeValue(registry, "weather"));
        assertEquals(0.0, stateGaugeValue(registry, "malaga-open-data"));
        assertEquals(2.0, callsCounterValue(registry, "weather", "failure"));
        assertEquals(0.0, callsCounterValue(registry, "malaga-open-data", "failure"));
        assertTrue(weatherCb.isOpen());
        assertFalse(trafficCb.isOpen());
    }

    @Test
    @DisplayName("HALF_OPEN debe permitir solo un probe concurrente y no ser consumido por isOpen() ni getState()")
    void shouldAllowOnlySingleConcurrentProbeInHalfOpen() throws Exception {
        CircuitBreaker cb = new CircuitBreaker("external-data-service", 2, 0.50, 100L, new SimpleMeterRegistry());
        cb.recordFailure();
        cb.recordFailure();
        assertTrue(cb.isOpen());

        Thread.sleep(150L);
        // getState() e isOpen() no deben consumir el probe
        assertEquals(CircuitState.HALF_OPEN, cb.getState());
        assertFalse(cb.isOpen());

        java.util.concurrent.CountDownLatch startLatch = new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.atomic.AtomicInteger allowedCount = new java.util.concurrent.atomic.AtomicInteger(0);
        java.util.concurrent.atomic.AtomicInteger rejectedCount = new java.util.concurrent.atomic.AtomicInteger(0);

        Thread t1 = new Thread(() -> {
            try {
                startLatch.await();
                if (cb.allowExecution()) {
                    allowedCount.incrementAndGet();
                } else {
                    rejectedCount.incrementAndGet();
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        Thread t2 = new Thread(() -> {
            try {
                startLatch.await();
                if (cb.allowExecution()) {
                    allowedCount.incrementAndGet();
                } else {
                    rejectedCount.incrementAndGet();
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });

        t1.start();
        t2.start();
        startLatch.countDown();
        t1.join();
        t2.join();

        assertEquals(1, allowedCount.get());
        assertEquals(1, rejectedCount.get());

        // Tras registrar éxito, el circuito vuelve a CLOSED y permite nuevas llamadas
        cb.recordSuccess();
        assertEquals(CircuitState.CLOSED, cb.getState());
        assertTrue(cb.allowExecution());
    }

    private double stateGaugeValue(SimpleMeterRegistry registry, String dependency) {
        Gauge gauge = registry.find("urbanpulse_circuit_breaker_state")
                .tag("dependency", dependency)
                .gauge();
        assertNotNull(gauge, "Gauge urbanpulse_circuit_breaker_state no registrado para " + dependency);
        return gauge.value();
    }

    private double failureRateGaugeValue(SimpleMeterRegistry registry, String dependency) {
        Gauge gauge = registry.find("urbanpulse_circuit_breaker_failure_rate")
                .tag("dependency", dependency)
                .gauge();
        assertNotNull(gauge, "Gauge urbanpulse_circuit_breaker_failure_rate no registrado para " + dependency);
        return gauge.value();
    }

    private double callsCounterValue(SimpleMeterRegistry registry, String dependency, String outcome) {
        Counter counter = registry.find("urbanpulse_circuit_breaker_calls_total")
                .tag("dependency", dependency)
                .tag("outcome", outcome)
                .counter();
        assertNotNull(counter, "Counter urbanpulse_circuit_breaker_calls_total no registrado para " + dependency + "/" + outcome);
        return counter.count();
    }
}
