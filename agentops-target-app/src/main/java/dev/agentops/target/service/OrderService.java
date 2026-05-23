package dev.agentops.target.service;

import dev.agentops.target.fault.FaultInjector;
import dev.agentops.target.model.Order;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

@Service
@Slf4j
public class OrderService {
    private final Map<Long, Order> orders = new ConcurrentHashMap<>();
    private final AtomicLong idGenerator = new AtomicLong(1);
    private final FaultInjector faultInjector;
    private final Counter ordersCreatedCounter;

    public OrderService(FaultInjector faultInjector, MeterRegistry registry) {
        this.faultInjector = faultInjector;
        this.ordersCreatedCounter = Counter.builder("orders.created.total")
                .description("Total orders created")
                .register(registry);
    }

    public Order createOrder(Order order) {
        faultInjector.maybeInjectLatency("createOrder");
        faultInjector.maybeInjectError("createOrder");

        order.setId(idGenerator.getAndIncrement());
        orders.put(order.getId(), order);
        ordersCreatedCounter.increment();
        log.info("Order created: id={}, customer={}, product={}", order.getId(), order.getCustomerName(), order.getProduct());
        return order;
    }

    public Optional<Order> getOrder(Long id) {
        faultInjector.maybeInjectLatency("getOrder");
        return Optional.ofNullable(orders.get(id));
    }

    public List<Order> getAllOrders() {
        faultInjector.maybeInjectLatency("getAllOrders");
        return new ArrayList<>(orders.values());
    }

    public Optional<Order> processPayment(Long id) {
        faultInjector.maybeInjectLatency("processPayment");
        faultInjector.maybeInjectError("processPayment");

        return Optional.ofNullable(orders.get(id)).map(order -> {
            order.setStatus(Order.OrderStatus.CONFIRMED);
            log.info("Payment processed: orderId={}, status={}", order.getId(), order.getStatus());
            return order;
        });
    }
}
