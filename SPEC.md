# EventTix Orders – Technical Specification

## 1. System Baseline
- `TODAY` = `EVENTTIX_TODAY` (`2026-12-19` in `.env`).
- Ticket types: `STANDARD`, `VIP`. Each event has separate price and capacity per type.
- Order statuses: `PENDING`, `PAID`, `CANCELLED`.
- **Held capacity** for `(eventId, ticketType)` = sum of `quantity` across all `PENDING` and `PAID` orders for that event and ticket type. `CANCELLED` orders do NOT hold capacity.

---

## 2. Feature 4.1: Pagination, Ticket Type Filter, and Order Cancellation

### 2.1 `GET /api/orders`
- Query parameters:
  - `status` (optional): `PENDING`, `PAID`, `CANCELLED`. Empty/omitted = all. Any other value -> `400`.
  - `ticketType` (optional): `STANDARD`, `VIP`. Empty/omitted = all. Any other value -> `400`.
  - `page` (optional, default `1`): must be an integer `>= 1`. Non-integer or `< 1` -> `400`.
  - `size` (optional, default `10`): must be an integer in `1..50`. Non-integer or outside `1..50` -> `400`.
- Behavior:
  - Filter orders (sorted ascending by `id`) by `status` and `ticketType`.
  - `totalItems` = count after filtering.
  - `totalPages = (int) Math.ceil((double) totalItems / size)` (returns `0` when `totalItems == 0`).
  - Slice from `(page - 1) * size` (inclusive) to `min(page * size, totalItems)` (exclusive).
  - If `page > totalPages` (including when `totalItems == 0`), return `200 OK` with `orders: []`, `page`, `size`, `totalItems`, `totalPages`.
- UI: Add `ticketType` dropdown filter (`Tất cả loại vé`, `STANDARD`, `VIP`) next to `status` filter.

### 2.2 `POST /api/orders/{id}/cancel`
- Lookup order by `id`; if not found -> `404`.
- Status & rescheduled rule:
  - If `PENDING` -> allowed.
  - If `PAID` AND `order.getEvent().isRescheduled()` is `true` -> allowed (see Section 5).
  - Otherwise (`PAID` on non-rescheduled event, or `CANCELLED`) -> `409`.
- Date rule:
  - Require `ChronoUnit.DAYS.between(TODAY, event.getEventDate()) >= 3`.
  - If `< 3` -> `409`.
- Action:
  - Set `status = CANCELLED` (do NOT delete the row in MySQL).
  - If previously `PAID` (rescheduled event), set `refundAmount = finalAmount`.
  - Return `200 OK` with `{ "order": <updatedOrder> }`.
- UI: Add "Huỷ" button on each eligible order row (or show disabled/error feedback cleanly).

---

## 3. Feature 4.2: Add Tickets with Fee and History

### 3.1 Database Table `ticket_additions`
Auto-created by JPA entity `TicketAddition`:
- `id` (BIGINT PK AI)
- `order_id` (BIGINT NOT NULL)
- `old_quantity` (INT NOT NULL)
- `new_quantity` (INT NOT NULL)
- `added_tickets` (INT NOT NULL)
- `fee` (INT NOT NULL)
- `created_at` (DATE NOT NULL)

### 3.2 `POST /api/orders/{id}/add-tickets`
- Request body: `{ "addedTickets": <int> }`.
- Validation & Edge Cases:
  - `addedTickets` missing, non-integer, `< 1`, or `> 6` -> `400`.
  - Order not found -> `404`.
  - Order status != `PENDING` -> `409`.
  - `eventDate <= TODAY` (event is today or already passed) -> `409`.
  - `order.addCount >= 2` (3rd attempt) -> `409`.
  - `heldTickets + addedTickets > capacityFor(ticketType)` -> `409` (exact match `== capacity` is allowed).
- Fee Calculation (per addition call, based on `ticketPrice = event.priceFor(ticketType)`):
  - First `min(addedTickets, 2)` tickets: full `ticketPrice`.
  - Remaining `max(0, addedTickets - 2)` tickets (from 3rd ticket onward): `15%` off -> `ticketPrice * 85 / 100` each.
  - `fee = fullCount * ticketPrice + discountedCount * (ticketPrice * 85 / 100)`.
- Persistence & Response:
  - `order.quantity += addedTickets`
  - `order.addCount += 1`
  - `order.addedFee += fee`
  - Insert `TicketAddition` row with `oldQuantity`, `newQuantity`, `addedTickets`, `fee`, `createdAt = TODAY`.
  - Return `200 OK` with `{ "order": savedOrder, "fee": fee, "history": historyList }`.

### 3.3 `GET /api/orders/{id}`
- Order not found -> `404`.
- Return `200 OK` with `{ "order": order, "history": additionRepository.findByOrderIdOrderByIdAsc(id) }`.
- UI: Each order has an "Thêm vé" action (modal or inline form) and a way to view addition history (persists across page reloads).

---

## 4. Feature 4.3: Payment with Discount Code and Sales Report

### 4.1 `POST /api/orders/{id}/pay`
- Request body (optional): `{ "discountCode": "<string>" }`.
- Validation & Edge Cases:
  - Order not found -> `404`.
  - Order status != `PENDING` -> `409`.
  - `eventDate < TODAY` -> `409` (`eventDate == TODAY` is allowed).
  - `subtotal = order.ticketAmount + order.addedFee`.
  - `discountCode`: if `null` or blank (`""`), treat as no code -> `discountCode = null`, `discount = 0`.
  - If non-blank: must equal `"TIX10"` (case-sensitive; `"tix10"` -> `400`).
  - `"TIX10"` requires `order.quantity >= 2`; if `order.quantity < 2` -> `400`.
  - `"TIX10"` discount = `Math.min(subtotal * 10 / 100, 150000)`.
- Persistence & Response:
  - `finalAmount = subtotal - discount`
  - Set `discountCode`, `discount`, `finalAmount`, `status = PAID`, `paidDate = TODAY`.
  - Return `200 OK` with `{ "order": savedOrder }`.

### 4.2 `GET /api/reports/sales?from=YYYY-MM-DD&to=YYYY-MM-DD`
- Validation:
  - Missing `from` or `to`, invalid calendar date (e.g. `2026-02-30`), or `from.isAfter(to)` -> `400`.
- Calculation:
  - Include only orders with `status == PAID` and `paidDate != null` and `!paidDate.isBefore(from)` and `!paidDate.isAfter(to)`.
  - `CANCELLED` orders are excluded.
  - `paidOrders`: count of matching orders.
  - `discountedOrders`: count of matching orders with `discount > 0`.
  - `discountRate`: `paidOrders == 0 ? 0 : (int) Math.round(discountedOrders * 100.0 / paidOrders)`.
  - `revenue`: sum of `finalAmount` across matching orders.
- Return `200 OK` with `{ "from": ..., "to": ..., "paidOrders": ..., "discountedOrders": ..., "discountRate": ..., "revenue": ... }`.
- UI: Payment action on `PENDING` orders (with optional `discountCode` input) and a Sales Report section with `from`/`to` date pickers.

---

## 5. Self-Decided Business Rule (Section 4.3 – Rescheduled Event Cancellation)
- **Câu hỏi (Question):** Khách đã thanh toán (`PAID`) vé của sự kiện đã đổi giờ (`rescheduled = true`, VD sự kiện #2 `Jazz by the Lake`) có được phép huỷ/trả vé không?
- **Quyết định (Decision):**
  1. **Cho phép huỷ** đơn đang ở trạng thái `PAID` nếu sự kiện của đơn đó có `rescheduled = true`.
  2. **Mức hoàn tiền:** Hoàn **100% số tiền thực thu (`finalAmount`)** vào cột `refundAmount` của đơn.
  3. **Điều kiện thời gian:** **Vẫn giữ** điều kiện còn ít nhất **3 ngày** trước ngày sự kiện (`eventDate - TODAY >= 3`).
- **Lý do (Rationale):** Việc ban tổ chức đổi giờ diễn ra sau khi mở bán làm thay đổi cam kết ban đầu với người mua, nên khách hàng đã thanh toán cần được quyền hoàn đủ 100% tiền đã trả (`finalAmount`). Tuy nhiên, vẫn giữ ngưỡng tối thiểu 3 ngày trước ngày diễn ra sự kiện để ban tổ chức chốt danh sách và kịp mở bán lại số vé được giải phóng.
- **Ca kiểm (Test Case):**
  - Đơn `#3` (sự kiện #2 `Jazz by the Lake`, `rescheduled = true`, `eventDate = 2026-12-26`, `status = PAID`, `finalAmount = 800000`, `quantity = 2`, `STANDARD`).
  - Với `TODAY = 2026-12-19`, ta có `2026-12-26 - 2026-12-19 = 7 >= 3`.
  - Gọi `POST /api/orders/3/cancel` → `200 OK`, `status = CANCELLED`, `refundAmount = 800000`, đồng thời 2 vé `STANDARD` được giải phóng khỏi sức chứa giữ chỗ.

---

## 6. Out of Scope (Phạm vi không làm)
- Không thêm đăng nhập, phân quyền người dùng.
- Không thêm CRUD (tạo/sửa/xoá) cho bảng `events`.
- Không tích hợp cổng thanh toán bên thứ ba.
- Không sửa `sample-agent.diff`, `database/init.sql`, hay thay đổi `EVENTTIX_TODAY`.
