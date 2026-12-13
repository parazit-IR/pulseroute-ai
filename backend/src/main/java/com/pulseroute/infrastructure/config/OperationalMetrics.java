package com.pulseroute.infrastructure.config;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

@Component
public class OperationalMetrics {

    private final Counter approvalsApprovedCounter;
    private final Counter approvalsRejectedCounter;
    private final Counter approvalsUnauthorizedCounter;
    private final Counter transfersExecutedCounter;
    private final Counter optimizationCallsCounter;
    private final Timer optimizationTimer;

    public OperationalMetrics(MeterRegistry registry) {
        this.approvalsApprovedCounter = Counter.builder("pulseroute.approvals.total")
                .tag("outcome", "approved")
                .description("Total approved operational recommendations")
                .register(registry);
        this.approvalsRejectedCounter = Counter.builder("pulseroute.approvals.total")
                .tag("outcome", "rejected")
                .description("Total rejected operational recommendations")
                .register(registry);
        this.approvalsUnauthorizedCounter = Counter.builder("pulseroute.approvals.total")
                .tag("outcome", "forbidden")
                .description("Total unauthorized approval attempts blocked")
                .register(registry);
        this.transfersExecutedCounter = Counter.builder("pulseroute.transfers.executed")
                .description("Total inter-warehouse transfers atomically executed")
                .register(registry);
        this.optimizationCallsCounter = Counter.builder("pulseroute.optimization.calls")
                .description("Total optimization solver invocations")
                .register(registry);
        this.optimizationTimer = Timer.builder("pulseroute.optimization.duration")
                .description("Optimization solve execution latency")
                .register(registry);
    }

    public void recordApproved() {
        approvalsApprovedCounter.increment();
    }

    public void recordRejected() {
        approvalsRejectedCounter.increment();
    }

    public void recordForbiddenApproval() {
        approvalsUnauthorizedCounter.increment();
    }

    public void recordTransferExecuted(int shipmentCount) {
        transfersExecutedCounter.increment(Math.max(1, shipmentCount));
    }

    public <T> T recordOptimization(Supplier<T> supplier) {
        optimizationCallsCounter.increment();
        long startNanos = System.nanoTime();
        try {
            return supplier.get();
        } finally {
            optimizationTimer.record(System.nanoTime() - startNanos, TimeUnit.NANOSECONDS);
        }
    }
}
