package com.eventtix.service;

import com.eventtix.dto.CreateOrderRequest;
import com.eventtix.exception.ApiException;
import com.eventtix.model.Event;
import com.eventtix.model.OrderStatus;
import com.eventtix.model.TicketAddition;
import com.eventtix.model.TicketOrder;
import com.eventtix.model.TicketType;
import com.eventtix.repository.EventRepository;
import com.eventtix.repository.TicketAdditionRepository;
import com.eventtix.repository.TicketOrderRepository;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TicketOrderService {
  public static final int MAX_TICKETS_PER_ORDER = 6;
  public static final int DEFAULT_PAGE_SIZE = 10;
  public static final int MAX_PAGE_SIZE = 50;
  public static final int MIN_DAYS_BEFORE_CANCEL = 3;
  public static final int MAX_ADDED_TICKETS = 6;
  public static final int MAX_ADD_COUNT = 2;
  public static final int FULL_PRICE_ADDED_TICKETS = 2;
  public static final int ADDED_TICKET_DISCOUNT_PERCENT = 15;
  public static final String DISCOUNT_CODE_TIX10 = "TIX10";
  public static final int TIX10_MIN_QUANTITY = 2;
  public static final int TIX10_DISCOUNT_PERCENT = 10;
  public static final int TIX10_MAX_DISCOUNT = 150000;
  private static final List<OrderStatus> HOLDING_STATUSES = List.of(OrderStatus.PENDING, OrderStatus.PAID);

  private final TicketOrderRepository orderRepository;
  private final EventRepository eventRepository;
  private final TicketAdditionRepository additionRepository;
  private final String configuredToday;

  public TicketOrderService(
      TicketOrderRepository orderRepository,
      EventRepository eventRepository,
      TicketAdditionRepository additionRepository,
      @Value("${eventtix.today:2026-12-19}") String configuredToday) {
    this.orderRepository = orderRepository;
    this.eventRepository = eventRepository;
    this.additionRepository = additionRepository;
    this.configuredToday = configuredToday;
  }

  public LocalDate getToday() {
    return LocalDate.parse(configuredToday);
  }

  private int parseIntParam(String rawValue, String fieldName, int defaultValue, int minValue, int maxValue) {
    if (rawValue == null || rawValue.isEmpty()) {
      return defaultValue;
    }
    if (!rawValue.matches("^-?\\d+$")) {
      throw new ApiException(HttpStatus.BAD_REQUEST, fieldName + " must be an integer");
    }
    long parsed;
    try {
      parsed = Long.parseLong(rawValue);
    } catch (NumberFormatException ex) {
      if (rawValue.startsWith("-")) {
        throw new ApiException(HttpStatus.BAD_REQUEST, fieldName + " must be between " + minValue + " and " + maxValue);
      }
      parsed = Integer.MAX_VALUE;
    }
    if (parsed < minValue || parsed > maxValue) {
      throw new ApiException(HttpStatus.BAD_REQUEST, fieldName + " must be between " + minValue + " and " + maxValue);
    }
    return (int) parsed;
  }

  private TicketType parseTicketType(String rawTicketType) {
    try {
      return TicketType.valueOf(rawTicketType);
    } catch (IllegalArgumentException | NullPointerException ex) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "ticketType must be STANDARD or VIP");
    }
  }

  private TicketOrder findOrder(Long orderId) {
    return orderRepository.findById(orderId)
        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Order not found"));
  }

  public Map<String, Object> getOrderDetail(Long orderId) {
    TicketOrder order = findOrder(orderId);
    List<TicketAddition> history = additionRepository.findByOrderIdOrderByIdAsc(orderId);
    return Map.of("order", order, "history", history);
  }

  public List<Event> listEvents() {
    return eventRepository.findAllByOrderByIdAsc();
  }

  public Map<String, Object> listOrders(String statusFilter, String ticketTypeFilter, String rawPage, String rawSize) {
    OrderStatus status = null;
    if (statusFilter != null && !statusFilter.isEmpty()) {
      try {
        status = OrderStatus.valueOf(statusFilter);
      } catch (IllegalArgumentException ex) {
        throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid status filter");
      }
    }
    TicketType ticketType = null;
    if (ticketTypeFilter != null && !ticketTypeFilter.isEmpty()) {
      ticketType = parseTicketType(ticketTypeFilter);
    }
    int page = parseIntParam(rawPage, "page", 1, 1, Integer.MAX_VALUE);
    int size = parseIntParam(rawSize, "size", DEFAULT_PAGE_SIZE, 1, MAX_PAGE_SIZE);

    List<TicketOrder> orders = orderRepository.findAllByOrderByIdAsc();
    if (status != null) {
      final OrderStatus targetStatus = status;
      orders = orders.stream().filter(o -> o.getStatus() == targetStatus).toList();
    }
    if (ticketType != null) {
      final TicketType targetType = ticketType;
      orders = orders.stream().filter(o -> o.getTicketType() == targetType).toList();
    }

    int totalItems = orders.size();
    int totalPages = (int) Math.ceil((double) totalItems / size);
    long fromIndex = (long) (page - 1) * size;
    List<TicketOrder> pageItems = fromIndex >= totalItems
        ? List.of()
        : orders.subList((int) fromIndex, (int) Math.min(fromIndex + size, totalItems));

    Map<String, Object> result = new LinkedHashMap<>();
    result.put("orders", pageItems);
    result.put("page", page);
    result.put("size", size);
    result.put("totalItems", totalItems);
    result.put("totalPages", totalPages);
    return result;
  }

  /** Tickets held by PENDING and PAID orders of one event and one ticket type. */
  private int countHeldTickets(Long eventId, TicketType ticketType) {
    return orderRepository.findByEventIdAndTicketTypeAndStatusIn(eventId, ticketType, HOLDING_STATUSES).stream()
        .mapToInt(TicketOrder::getQuantity)
        .sum();
  }

  public TicketOrder createOrder(CreateOrderRequest request) {
    if (request == null || request.getCustomerName() == null || request.getCustomerName().isBlank()) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "customerName is required");
    }
    if (request.getEventId() == null) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "eventId is required");
    }
    TicketType ticketType = parseTicketType(request.getTicketType());
    Integer quantity = request.getQuantity();
    if (quantity == null || quantity < 1 || quantity > MAX_TICKETS_PER_ORDER) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "quantity must be a whole number from 1 to 6");
    }
    Event event = eventRepository.findById(request.getEventId())
        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Event not found"));
    if (event.getEventDate().isBefore(getToday())) {
      throw new ApiException(HttpStatus.CONFLICT, "The event is already over");
    }
    if (countHeldTickets(event.getId(), ticketType) + quantity > event.capacityFor(ticketType)) {
      throw new ApiException(HttpStatus.CONFLICT, "Not enough " + ticketType + " seats left for this event");
    }

    TicketOrder order = new TicketOrder();
    order.setEvent(event);
    order.setCustomerName(request.getCustomerName().trim());
    order.setTicketType(ticketType);
    order.setQuantity(quantity);
    order.setTicketAmount(quantity * event.priceFor(ticketType));
    order.setStatus(OrderStatus.PENDING);
    return orderRepository.save(order);
  }

  @Transactional
  public TicketOrder cancelOrder(Long orderId) {
    TicketOrder order = findOrder(orderId);
    if (order.getStatus() == OrderStatus.CANCELLED) {
      throw new ApiException(HttpStatus.CONFLICT, "Order is already cancelled");
    }
    if (order.getStatus() == OrderStatus.PAID && !order.getEvent().isRescheduled()) {
      throw new ApiException(HttpStatus.CONFLICT, "Only PENDING orders can be cancelled");
    }
    long daysBeforeEvent = ChronoUnit.DAYS.between(getToday(), order.getEvent().getEventDate());
    if (daysBeforeEvent < MIN_DAYS_BEFORE_CANCEL) {
      throw new ApiException(HttpStatus.CONFLICT, "Orders can only be cancelled at least 3 days before the event");
    }
    if (order.getStatus() == OrderStatus.PAID && order.getEvent().isRescheduled()) {
      order.setRefundAmount(order.getFinalAmount());
    }
    order.setStatus(OrderStatus.CANCELLED);
    return orderRepository.save(order);
  }

  @Transactional
  public Map<String, Object> addTickets(Long orderId, Integer addedTickets) {
    if (addedTickets == null || addedTickets < 1 || addedTickets > MAX_ADDED_TICKETS) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "addedTickets must be a whole number from 1 to 6");
    }
    TicketOrder order = findOrder(orderId);
    if (order.getStatus() != OrderStatus.PENDING) {
      throw new ApiException(HttpStatus.CONFLICT, "Only PENDING orders can get more tickets");
    }
    Event event = order.getEvent();
    LocalDate today = getToday();
    if (!event.getEventDate().isAfter(today)) {
      throw new ApiException(HttpStatus.CONFLICT, "The event takes place today or is already over");
    }
    if (order.getAddCount() >= MAX_ADD_COUNT) {
      throw new ApiException(HttpStatus.CONFLICT, "Tickets can be added at most 2 times");
    }
    int heldTickets = countHeldTickets(event.getId(), order.getTicketType());
    if (heldTickets + addedTickets > event.capacityFor(order.getTicketType())) {
      throw new ApiException(HttpStatus.CONFLICT, "Not enough " + order.getTicketType() + " seats left for this event");
    }

    int ticketPrice = event.priceFor(order.getTicketType());
    int fullCount = Math.min(addedTickets, FULL_PRICE_ADDED_TICKETS);
    int discountedCount = Math.max(0, addedTickets - FULL_PRICE_ADDED_TICKETS);
    int discountedPrice = ticketPrice * (100 - ADDED_TICKET_DISCOUNT_PERCENT) / 100;
    int fee = fullCount * ticketPrice + discountedCount * discountedPrice;

    int oldQuantity = order.getQuantity();
    order.setQuantity(oldQuantity + addedTickets);
    order.setAddCount(order.getAddCount() + 1);
    order.setAddedFee(order.getAddedFee() + fee);
    TicketOrder saved = orderRepository.save(order);

    TicketAddition addition = new TicketAddition();
    addition.setOrderId(orderId);
    addition.setOldQuantity(oldQuantity);
    addition.setNewQuantity(oldQuantity + addedTickets);
    addition.setAddedTickets(addedTickets);
    addition.setFee(fee);
    addition.setCreatedAt(today);
    additionRepository.save(addition);

    List<TicketAddition> history = additionRepository.findByOrderIdOrderByIdAsc(orderId);
    return Map.of("order", saved, "fee", fee, "history", history);
  }

  @Transactional
  public TicketOrder payOrder(Long orderId, String rawDiscountCode) {
    TicketOrder order = findOrder(orderId);
    if (order.getStatus() != OrderStatus.PENDING) {
      throw new ApiException(HttpStatus.CONFLICT, "Only PENDING orders can be paid");
    }
    LocalDate today = getToday();
    if (order.getEvent().getEventDate().isBefore(today)) {
      throw new ApiException(HttpStatus.CONFLICT, "Cannot pay for an event that has already passed");
    }

    int subtotal = order.getTicketAmount() + order.getAddedFee();
    String appliedCode = null;
    int discount = 0;

    if (rawDiscountCode != null && !rawDiscountCode.isBlank()) {
      if (!DISCOUNT_CODE_TIX10.equals(rawDiscountCode)) {
        throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid discount code");
      }
      if (order.getQuantity() < TIX10_MIN_QUANTITY) {
        throw new ApiException(HttpStatus.BAD_REQUEST, "TIX10 requires at least 2 tickets");
      }
      appliedCode = DISCOUNT_CODE_TIX10;
      discount = Math.min(subtotal * TIX10_DISCOUNT_PERCENT / 100, TIX10_MAX_DISCOUNT);
    }

    order.setDiscountCode(appliedCode);
    order.setDiscount(discount);
    order.setFinalAmount(subtotal - discount);
    order.setStatus(OrderStatus.PAID);
    order.setPaidDate(today);
    return orderRepository.save(order);
  }

  private LocalDate parseRequiredDate(String rawDate, String fieldName) {
    if (rawDate == null || rawDate.isBlank()) {
      throw new ApiException(HttpStatus.BAD_REQUEST, fieldName + " is required (YYYY-MM-DD)");
    }
    try {
      return LocalDate.parse(rawDate);
    } catch (DateTimeParseException ex) {
      throw new ApiException(HttpStatus.BAD_REQUEST, fieldName + " must be a valid date (YYYY-MM-DD)");
    }
  }

  public Map<String, Object> getSalesReport(String rawFrom, String rawTo) {
    LocalDate from = parseRequiredDate(rawFrom, "from");
    LocalDate to = parseRequiredDate(rawTo, "to");
    if (from.isAfter(to)) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "from must not be after to");
    }

    List<TicketOrder> paidOrdersInRange = orderRepository.findAllByOrderByIdAsc().stream()
        .filter(o -> o.getStatus() == OrderStatus.PAID
            && o.getPaidDate() != null
            && !o.getPaidDate().isBefore(from)
            && !o.getPaidDate().isAfter(to))
        .toList();

    int paidOrders = paidOrdersInRange.size();
    int discountedOrders = (int) paidOrdersInRange.stream()
        .filter(o -> o.getDiscount() > 0)
        .count();
    int discountRate = paidOrders == 0
        ? 0
        : (int) Math.round(discountedOrders * 100.0 / paidOrders);
    int revenue = paidOrdersInRange.stream()
        .mapToInt(TicketOrder::getFinalAmount)
        .sum();

    Map<String, Object> report = new LinkedHashMap<>();
    report.put("from", from.toString());
    report.put("to", to.toString());
    report.put("paidOrders", paidOrders);
    report.put("discountedOrders", discountedOrders);
    report.put("discountRate", discountRate);
    report.put("revenue", revenue);
    return report;
  }
}
