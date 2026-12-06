package com.restaurant.rms.service.impl;

import com.restaurant.rms.dto.request.CreateOrderRequest;
import com.restaurant.rms.dto.request.OrderItemRequest;
import com.restaurant.rms.dto.request.OrderStatusUpdateRequest;
import com.restaurant.rms.dto.response.OrderResponse;
import com.restaurant.rms.dto.response.PagedResponse;
import com.restaurant.rms.entity.*;
import com.restaurant.rms.entity.enums.*;
import com.restaurant.rms.exception.InvalidOperationException;
import com.restaurant.rms.exception.ResourceNotFoundException;
import com.restaurant.rms.repository.*;
import com.restaurant.rms.service.AuditService;
import com.restaurant.rms.service.OrderService;
import com.restaurant.rms.service.pricing.OrderTotalCalculator;
import com.restaurant.rms.service.support.IngredientStockManager;
import com.restaurant.rms.websocket.WebSocketEventPublisher;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class OrderServiceImpl implements OrderService {

    private final OrderRepository orderRepository;
    private final OrderItemRepository orderItemRepository;
    private final MenuItemRepository menuItemRepository;
    private final RestaurantTableRepository tableRepository;
    private final UserRepository userRepository;
    private final IngredientStockManager stockManager;
    private final OrderTotalCalculator totalCalculator;
    private final AuditService auditService;
    private final WebSocketEventPublisher wsPublisher;

    // ──────────────────────────────────────────────────────────────────
    //  Create Order
    // ──────────────────────────────────────────────────────────────────

    @Override
    @Transactional
    public OrderResponse createOrder(CreateOrderRequest request, Long waiterId) {
        RestaurantTable table = findUsableTable(request.getTableId());
        User waiter = userRepository.findById(waiterId)
                .orElseThrow(() -> new ResourceNotFoundException("User", "id", waiterId));

        Order order = Order.builder()
                .table(table)
                .waiter(waiter)
                .status(OrderStatus.PENDING)
                .orderType(request.getOrderType())
                .notes(request.getNotes())
                .deliveryAddress(request.getDeliveryAddress())
                .totalAmount(BigDecimal.ZERO)
                .items(new ArrayList<>())
                .build();
        Order savedOrder = orderRepository.save(order);

        for (OrderItemRequest itemReq : request.getItems()) {
            addLine(savedOrder, itemReq, "createOrder");
        }
        if (table != null) {
            changeTableStatus(table, TableStatus.OCCUPIED);
        }

        recalculateTotal(savedOrder);
        savedOrder = orderRepository.save(savedOrder);

        wsPublisher.publishNewOrder(savedOrder);
        String tableLabel = table != null ? String.valueOf(table.getTableNumber()) : "N/A";
        auditService.log("Order", savedOrder.getId(), AuditAction.CREATE,
                null, "status=PENDING table=" + tableLabel);
        log.info("Created order id={} table={} items={}", savedOrder.getId(),
                tableLabel, savedOrder.getItems().size());
        return toResponseWithItems(savedOrder);
    }

    // ──────────────────────────────────────────────────────────────────
    //  Update Order Status
    // ──────────────────────────────────────────────────────────────────

    @Override
    @Transactional
    public OrderResponse updateOrderStatus(Long id, OrderStatusUpdateRequest request) {
        Order order = getOrderOrThrow(id);
        OrderStatus from = order.getStatus();
        OrderStatus to   = request.getStatus();

        validateTransition(from, to);

        if (to == OrderStatus.CANCELLED && from.isAcceptedByKitchen()) {
            restoreInventory(order);
        }

        if (to.isTerminal() && order.getTable() != null) {
            changeTableStatus(order.getTable(), TableStatus.AVAILABLE);
        }

        order.setStatus(to);
        Order saved = orderRepository.save(order);

        wsPublisher.publishOrderStatusChange(saved);
        auditService.log("Order", id, AuditAction.UPDATE, from.name(), to.name());
        log.info("Order id={} status {} → {}", id, from, to);
        return toResponseWithItems(saved);
    }

    // ──────────────────────────────────────────────────────────────────
    //  Add / Remove Items
    // ──────────────────────────────────────────────────────────────────

    @Override
    @Transactional
    public OrderResponse addItemToOrder(Long orderId, OrderItemRequest itemReq) {
        Order order = getOrderOrThrow(orderId);
        assertEditable(order);

        addLine(order, itemReq, "addItem");

        recalculateTotal(order);
        return toResponseWithItems(orderRepository.save(order));
    }

    @Override
    @Transactional
    public OrderResponse removeItemFromOrder(Long orderId, Long orderItemId) {
        Order order = getOrderOrThrow(orderId);
        assertEditable(order);

        OrderItem item = orderItemRepository.findById(orderItemId)
                .orElseThrow(() -> new ResourceNotFoundException("OrderItem", "id", orderItemId));
        if (!item.getOrder().getId().equals(orderId)) {
            throw new InvalidOperationException("removeItem", "item does not belong to order " + orderId);
        }

        stockManager.release(item.getMenuItem(), item.getQuantity());

        order.getItems().remove(item);
        orderItemRepository.delete(item);

        recalculateTotal(order);
        return toResponseWithItems(orderRepository.save(order));
    }

    // ──────────────────────────────────────────────────────────────────
    //  Queries
    // ──────────────────────────────────────────────────────────────────

    @Override
    @Transactional(readOnly = true)
    public OrderResponse findById(Long id) {
        return toResponseWithItems(getOrderOrThrow(id));
    }

    @Override
    @Transactional(readOnly = true)
    public PagedResponse<OrderResponse> findAll(Pageable pageable,
                                                 OrderStatus status,
                                                 LocalDate from,
                                                 LocalDate to,
                                                 Long tableId,
                                                 Long waiterId) {
        List<Order> all = orderRepository.findAll();
        List<Order> filtered = all.stream()
                .filter(o -> status   == null || o.getStatus() == status)
                .filter(o -> tableId  == null || (o.getTable() != null && o.getTable().getId().equals(tableId)))
                .filter(o -> waiterId == null || (o.getWaiter() != null && o.getWaiter().getId().equals(waiterId)))
                .filter(o -> from == null || !o.getCreatedAt().toLocalDate().isBefore(from))
                .filter(o -> to   == null || !o.getCreatedAt().toLocalDate().isAfter(to))
                .collect(Collectors.toList());

        int start = (int) pageable.getOffset();
        int end   = Math.min(start + pageable.getPageSize(), filtered.size());
        List<Order> pageContent = start < filtered.size() ? filtered.subList(start, end) : List.of();
        Page<Order> page = new PageImpl<>(pageContent, pageable, filtered.size());
        return PagedResponse.from(page, this::toResponseWithItems);
    }

    @Override
    @Transactional
    public OrderResponse cancelOrder(Long id, String reason) {
        return changeStatus(id, OrderStatus.CANCELLED, reason);
    }

    @Override
    @Transactional
    public OrderResponse completeOrder(Long id) {
        return changeStatus(id, OrderStatus.COMPLETED, null);
    }

    // ──────────────────────────────────────────────────────────────────
    //  Private helpers
    // ──────────────────────────────────────────────────────────────────

    private OrderResponse changeStatus(Long id, OrderStatus target, String reason) {
        OrderStatusUpdateRequest req = new OrderStatusUpdateRequest();
        req.setStatus(target);
        req.setReason(reason);
        return updateOrderStatus(id, req);
    }

    /** Loads the table and checks that guests can be seated at it; {@code null} for takeaway. */
    private RestaurantTable findUsableTable(Long tableId) {
        if (tableId == null) {
            return null;
        }
        RestaurantTable table = tableRepository.findById(tableId)
                .orElseThrow(() -> new ResourceNotFoundException("RestaurantTable", "id", tableId));
        if (table.getStatus() == TableStatus.RESERVED || table.getStatus() == TableStatus.MAINTENANCE) {
            throw new InvalidOperationException("createOrder",
                    "table " + table.getTableNumber() + " is " + table.getStatus());
        }
        return table;
    }

    /**
     * Single place where an order line is created: used by both createOrder and
     * addItemToOrder, which previously each had their own copy of this code.
     */
    private void addLine(Order order, OrderItemRequest itemReq, String operation) {
        MenuItem menuItem = findAvailableMenuItem(itemReq.getMenuItemId(), operation);
        stockManager.consume(menuItem, itemReq.getQuantity());

        OrderItem orderItem = OrderItem.builder()
                .order(order)
                .menuItem(menuItem)
                .quantity(itemReq.getQuantity())
                .unitPrice(menuItem.getPrice())
                .specialNotes(itemReq.getSpecialNotes())
                .status(OrderItemStatus.PENDING)
                .build();
        orderItemRepository.save(orderItem);
        order.getItems().add(orderItem);
    }

    private MenuItem findAvailableMenuItem(Long menuItemId, String operation) {
        MenuItem menuItem = menuItemRepository.findById(menuItemId)
                .orElseThrow(() -> new ResourceNotFoundException("MenuItem", "id", menuItemId));
        if (!Boolean.TRUE.equals(menuItem.getIsAvailable())) {
            throw new InvalidOperationException(operation,
                    "menu item '" + menuItem.getName() + "' is not available");
        }
        return menuItem;
    }

    private void changeTableStatus(RestaurantTable table, TableStatus status) {
        table.setStatus(status);
        tableRepository.save(table);
    }

    private void restoreInventory(Order order) {
        List<OrderItem> items = orderItemRepository.findByOrder(order);
        for (OrderItem oi : items) {
            stockManager.release(oi.getMenuItem(), oi.getQuantity());
        }
    }

    private void recalculateTotal(Order order) {
        List<OrderItem> items = order.getItems().isEmpty()
                ? orderItemRepository.findByOrder(order)
                : order.getItems();
        order.setTotalAmount(totalCalculator.total(items));
    }

    private void validateTransition(OrderStatus from, OrderStatus to) {
        if (!from.canTransitionTo(to)) {
            throw new InvalidOperationException("updateOrderStatus",
                    "illegal transition " + from + " → " + to);
        }
    }

    private void assertEditable(Order order) {
        if (!order.getStatus().isEditable()) {
            throw new InvalidOperationException("editOrder",
                    "order cannot be edited in status: " + order.getStatus());
        }
    }

    private Order getOrderOrThrow(Long id) {
        return orderRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Order", "id", id));
    }

    private OrderResponse toResponseWithItems(Order order) {
        // Eagerly load items for the response
        List<OrderItem> items = orderItemRepository.findByOrder(order);
        order.setItems(new ArrayList<>(items));
        return OrderResponse.from(order);
    }
}
