package com.eventtix.model;

import jakarta.persistence.*;
import java.time.LocalDate;

@Entity
@Table(name = "ticket_additions")
public class TicketAddition {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(name = "order_id", nullable = false)
  private Long orderId;

  @Column(name = "old_quantity", nullable = false)
  private int oldQuantity;

  @Column(name = "new_quantity", nullable = false)
  private int newQuantity;

  @Column(name = "added_tickets", nullable = false)
  private int addedTickets;

  @Column(nullable = false)
  private int fee;

  @Column(name = "created_at", nullable = false)
  private LocalDate createdAt;

  public Long getId() { return id; }
  public void setId(Long id) { this.id = id; }

  public Long getOrderId() { return orderId; }
  public void setOrderId(Long orderId) { this.orderId = orderId; }

  public int getOldQuantity() { return oldQuantity; }
  public void setOldQuantity(int oldQuantity) { this.oldQuantity = oldQuantity; }

  public int getNewQuantity() { return newQuantity; }
  public void setNewQuantity(int newQuantity) { this.newQuantity = newQuantity; }

  public int getAddedTickets() { return addedTickets; }
  public void setAddedTickets(int addedTickets) { this.addedTickets = addedTickets; }

  public int getFee() { return fee; }
  public void setFee(int fee) { this.fee = fee; }

  public LocalDate getCreatedAt() { return createdAt; }
  public void setCreatedAt(LocalDate createdAt) { this.createdAt = createdAt; }
}
