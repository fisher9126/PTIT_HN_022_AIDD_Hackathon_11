package com.eventtix.controller;

import com.eventtix.dto.AddTicketsRequest;
import com.eventtix.dto.CreateOrderRequest;
import com.eventtix.dto.PayOrderRequest;
import com.eventtix.model.TicketOrder;
import com.eventtix.service.TicketOrderService;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/orders")
public class TicketOrderController {
  private final TicketOrderService orderService;

  public TicketOrderController(TicketOrderService orderService) {
    this.orderService = orderService;
  }

  @GetMapping
  public Map<String, Object> listOrders(
      @RequestParam(required = false) String status,
      @RequestParam(required = false) String ticketType,
      @RequestParam(required = false) String page,
      @RequestParam(required = false) String size) {
    return orderService.listOrders(status, ticketType, page, size);
  }

  @GetMapping("/{id}")
  public Map<String, Object> getOrderDetail(@PathVariable Long id) {
    return orderService.getOrderDetail(id);
  }

  @PostMapping
  public ResponseEntity<Map<String, TicketOrder>> createOrder(@RequestBody CreateOrderRequest request) {
    TicketOrder created = orderService.createOrder(request);
    return ResponseEntity.status(HttpStatus.CREATED).body(Map.of("order", created));
  }

  @PostMapping("/{id}/cancel")
  public Map<String, TicketOrder> cancelOrder(@PathVariable Long id) {
    return Map.of("order", orderService.cancelOrder(id));
  }

  @PostMapping("/{id}/add-tickets")
  public Map<String, Object> addTickets(
      @PathVariable Long id,
      @RequestBody(required = false) AddTicketsRequest request) {
    Integer addedTickets = request != null ? request.getAddedTickets() : null;
    return orderService.addTickets(id, addedTickets);
  }

  @PostMapping("/{id}/pay")
  public Map<String, TicketOrder> payOrder(
      @PathVariable Long id,
      @RequestBody(required = false) PayOrderRequest request) {
    String discountCode = request != null ? request.getDiscountCode() : null;
    return Map.of("order", orderService.payOrder(id, discountCode));
  }
}
