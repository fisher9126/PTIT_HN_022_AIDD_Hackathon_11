# PHIẾU NỘP BÀI – HACKATHON 01

- **Mã đề:** 11
- **Họ và tên:** (Điền họ và tên của bạn)
- **Lớp:** (Điền tên lớp của bạn)
- **Link repository GitHub:** (Điền link repo `[Tên Lớp]_AIDD_Hackathon01` sau khi push)
- **Hệ điều hành:** macOS
- **Phiên bản Java, Node.js:** Java `17.0.20.1` (OpenJDK Homebrew), Node.js `v22.18.0`

---

## 1. Tài liệu chuẩn bị trước khi giao việc cho agent (mục 4.5)

```text
- Quy ước dự án: AGENTS.md
- Đặc tả kỹ thuật & trường hợp biên & phạm vi không làm: SPEC.md
  + Quy tắc tự quyết về hoàn vé khi sự kiện đổi giờ (mục 4.3): SPEC.md -> Mục "5. Self-Decided Business Rule (Section 4.3 – Rescheduled Event Cancellation)"
    (Cho phép huỷ đơn PAID của sự kiện có rescheduled = true, hoàn 100% finalAmount vào refundAmount, vẫn giữ điều kiện eventDate - TODAY >= 3 ngày.)
- Kế hoạch chia bước & cách kiểm từng bước: PLAN.md
```

---

## 2. Bằng chứng chạy thật – mục 4.1 (Phân trang, lọc loại vé, huỷ đơn)

```shell
curl -sS -w "\nHTTP:%{http_code}\n" "http://localhost:8080/api/orders?page=5&size=5"
curl -sS -w "\nHTTP:%{http_code}\n" "http://localhost:8080/api/orders?page=6&size=5"
curl -sS -w "\nHTTP:%{http_code}\n" "http://localhost:8080/api/orders?page=0&size=5"
curl -sS -w "\nHTTP:%{http_code}\n" "http://localhost:8080/api/orders?size=51"
curl -sS -w "\nHTTP:%{http_code}\n" "http://localhost:8080/api/orders?ticketType=VIP&status=PAID"
curl -sS -w "\nHTTP:%{http_code}\n" "http://localhost:8080/api/orders?ticketType=GOLD"
curl -sS -w "\nHTTP:%{http_code}\n" -X POST "http://localhost:8080/api/orders/5/cancel"
curl -sS -w "\nHTTP:%{http_code}\n" -X POST "http://localhost:8080/api/orders/999/cancel"
curl -sS -w "\nHTTP:%{http_code}\n" -X POST "http://localhost:8080/api/orders/1/cancel"
```

```text
1) GET /api/orders?page=5&size=5 -> HTTP 200
   orders: [#21, #22], "page":5, "size":5, "totalItems":22, "totalPages":5

2) GET /api/orders?page=6&size=5 -> HTTP 200
   {"orders":[],"page":6,"size":5,"totalItems":22,"totalPages":5}

3) GET /api/orders?page=0&size=5 -> HTTP 400
   {"error":"page must be between 1 and 2147483647"}

4) GET /api/orders?size=51 -> HTTP 400
   {"error":"size must be between 1 and 50"}

5) GET /api/orders?ticketType=VIP&status=PAID -> HTTP 200
   orders: [#10, #14, #15, #17], "totalItems":4, "totalPages":1

6) GET /api/orders?ticketType=GOLD -> HTTP 400
   {"error":"ticketType must be STANDARD or VIP"}

7) POST /api/orders/5/cancel (sự kiện 2026-12-21, còn 2 ngày < 3) -> HTTP 409
   {"error":"Orders can only be cancelled at least 3 days before the event"}

8) POST /api/orders/999/cancel -> HTTP 404
   {"error":"Order not found"}

9) POST /api/orders/1/cancel (PENDING, sự kiện 2026-12-22, còn 3 ngày) -> HTTP 200
   {"order":{"id":1,...,"status":"CANCELLED",...,"refundAmount":0}}
```

---

## 3. Bằng chứng chạy thật – mục 4.2 (Thêm vé và lịch sử)

```shell
curl -sS -w "\nHTTP:%{http_code}\n" -X POST "http://localhost:8080/api/orders/19/add-tickets" -H "Content-Type: application/json" -d '{"addedTickets":2}'
curl -sS -w "\nHTTP:%{http_code}\n" -X POST "http://localhost:8080/api/orders/9/add-tickets" -H "Content-Type: application/json" -d '{"addedTickets":1}'
curl -sS -w "\nHTTP:%{http_code}\n" -X POST "http://localhost:8080/api/orders/7/add-tickets" -H "Content-Type: application/json" -d '{"addedTickets":7}'
curl -sS -w "\nHTTP:%{http_code}\n" -X POST "http://localhost:8080/api/orders/8/add-tickets" -H "Content-Type: application/json" -d '{"addedTickets":2}'
curl -sS -w "\nHTTP:%{http_code}\n" -X POST "http://localhost:8080/api/orders/8/add-tickets" -H "Content-Type: application/json" -d '{"addedTickets":1}'
curl -sS -w "\nHTTP:%{http_code}\n" -X POST "http://localhost:8080/api/orders/7/add-tickets" -H "Content-Type: application/json" -d '{"addedTickets":4}'
curl -sS -w "\nHTTP:%{http_code}\n" "http://localhost:8080/api/orders/7"
```

```text
1) POST /api/orders/19/add-tickets (sự kiện #3 diễn ra 2026-12-19 = TODAY) -> HTTP 409
   {"error":"The event takes place today or is already over"}

2) POST /api/orders/9/add-tickets (đã addCount = 2) -> HTTP 409
   {"error":"Tickets can be added at most 2 times"}

3) POST /api/orders/7/add-tickets {"addedTickets":7} -> HTTP 400
   {"error":"addedTickets must be a whole number from 1 to 6"}

4) POST /api/orders/8/add-tickets {"addedTickets":2} (event #5 VIP có 6 chỗ, đang giữ 5) -> HTTP 409
   {"error":"Not enough VIP seats left for this event"}

5) POST /api/orders/8/add-tickets {"addedTickets":1} (vừa đủ 6/6 chỗ) -> HTTP 200
   {"order":{...,"quantity":4,"addCount":1,"addedFee":1200000,...},"fee":1200000,"history":[{"id":1,"orderId":8,"oldQuantity":3,"newQuantity":4,"addedTickets":1,"fee":1200000,"createdAt":"2026-12-19"}]}

6) POST /api/orders/7/add-tickets {"addedTickets":4} (STANDARD giá 500.000: 2*500.000 + 2*425.000) -> HTTP 200
   {"order":{...,"quantity":10,"addCount":1,"addedFee":1850000,...},"fee":1850000,"history":[{"id":2,"orderId":7,"oldQuantity":6,"newQuantity":10,"addedTickets":4,"fee":1850000,"createdAt":"2026-12-19"}]}

7) GET /api/orders/7 -> HTTP 200
   {"history":[{"id":2,"orderId":7,"oldQuantity":6,"newQuantity":10,"addedTickets":4,"fee":1850000,"createdAt":"2026-12-19"}],"order":{...,"quantity":10,"addedFee":1850000,...}}
```

---

## 4. Bằng chứng chạy thật – mục 4.3 (Thanh toán và báo cáo)

```shell
curl -sS -w "\nHTTP:%{http_code}\n" -X POST "http://localhost:8080/api/orders/13/pay" -H "Content-Type: application/json" -d '{"discountCode":"TIX10"}'
curl -sS -w "\nHTTP:%{http_code}\n" -X POST "http://localhost:8080/api/orders/13/pay" -H "Content-Type: application/json" -d '{"discountCode":"tix10"}'
curl -sS -w "\nHTTP:%{http_code}\n" -X POST "http://localhost:8080/api/orders/13/pay" -H "Content-Type: application/json" -d '{}'
curl -sS -w "\nHTTP:%{http_code}\n" -X POST "http://localhost:8080/api/orders/20/pay" -H "Content-Type: application/json" -d '{"discountCode":"TIX10"}'
curl -sS -w "\nHTTP:%{http_code}\n" -X POST "http://localhost:8080/api/orders/7/pay" -H "Content-Type: application/json" -d '{"discountCode":"TIX10"}'
curl -sS -w "\nHTTP:%{http_code}\n" -X POST "http://localhost:8080/api/orders/1/pay" -H "Content-Type: application/json" -d '{}'
curl -sS -w "\nHTTP:%{http_code}\n" -X POST "http://localhost:8080/api/orders/3/cancel"
curl -sS -w "\nHTTP:%{http_code}\n" "http://localhost:8080/api/reports/sales?from=2026-12-10&to=2026-12-19"
curl -sS -w "\nHTTP:%{http_code}\n" "http://localhost:8080/api/reports/sales?from=2026-12-20&to=2026-12-19"
curl -sS -w "\nHTTP:%{http_code}\n" "http://localhost:8080/api/reports/sales?from=2026-02-30&to=2026-12-19"
```

```text
1) POST /api/orders/13/pay {"discountCode":"TIX10"} (đơn 1 vé) -> HTTP 400
   {"error":"TIX10 requires at least 2 tickets"}

2) POST /api/orders/13/pay {"discountCode":"tix10"} (sai chữ hoa/thường) -> HTTP 400
   {"error":"Invalid discount code"}

3) POST /api/orders/13/pay {} (không mã, sự kiện hôm nay 2026-12-19) -> HTTP 200
   {"order":{"id":13,...,"status":"PAID","discountCode":null,"discount":0,"finalAmount":350000,"paidDate":"2026-12-19"}}

4) POST /api/orders/20/pay {"discountCode":"TIX10"} (tạm tính 400k + 400k = 800k, giảm 10% = 80k) -> HTTP 200
   {"order":{"id":20,...,"status":"PAID","discountCode":"TIX10","discount":80000,"finalAmount":720000,"paidDate":"2026-12-19"}}

5) POST /api/orders/7/pay {"discountCode":"TIX10"} (tạm tính 3.000k + 1.850k = 4.850k, 10% = 485k -> trần 150k) -> HTTP 200
   {"order":{"id":7,...,"status":"PAID","discountCode":"TIX10","discount":150000,"finalAmount":4700000,"paidDate":"2026-12-19"}}

6) POST /api/orders/1/pay {} (đơn đã CANCELLED) -> HTTP 409
   {"error":"Only PENDING orders can be paid"}

7) POST /api/orders/3/cancel (đơn PAID của sự kiện #2 rescheduled=true, còn 7 ngày >= 3) -> HTTP 200
   {"order":{"id":3,...,"status":"CANCELLED","finalAmount":800000,"refundAmount":800000}}

8) GET /api/reports/sales?from=2026-12-10&to=2026-12-19 -> HTTP 200
   {"from":"2026-12-10","to":"2026-12-19","paidOrders":9,"discountedOrders":6,"discountRate":67,"revenue":13755000}

9) GET /api/reports/sales?from=2026-12-20&to=2026-12-19 -> HTTP 400
   {"error":"from must not be after to"}

10) GET /api/reports/sales?from=2026-02-30&to=2026-12-19 -> HTTP 400
    {"error":"from must be a valid date (YYYY-MM-DD)"}
```

---

## 5. Phản biện mã agent – mục 4.4 (`sample-agent.diff`)

| STT | Đoạn mã lỗi | Hậu quả khi chạy thật (ví dụ bằng dữ liệu mẫu) | Cách sửa đúng |
|---|---|---|---|
| 1 | `TicketOrderService.java` (dòng +245):<br>`int totalPages = (int) Math.ceil(totalItems / size);` | Chia số nguyên `totalItems / size` trước rồi mới `Math.ceil` nên bị làm tròn xuống thay vì làm tròn lên. VD với 22 đơn mẫu và `size = 5`: `22 / 5 = 4` → `totalPages = 4` (sai, đúng phải là `5`), khiến giao diện không hiển thị trang 5 (#21, #22). | Ép kiểu sang `double` trước khi chia:<br>`int totalPages = (int) Math.ceil((double) totalItems / size);` |
| 2 | `TicketOrderService.java` (dòng +282 trong `cancelOrder`):<br>`TicketOrder order = orderRepository.findById(orderId).get();` | Gọi `.get()` trực tiếp trên `Optional` mà không kiểm tra tồn tại. Khi huỷ một đơn không tồn tại (VD `POST /api/orders/999/cancel`), server ném `NoSuchElementException` và trả lỗi `500` thay vì `404`. | Dùng helper `findOrder(orderId)` để ném `ApiException(HttpStatus.NOT_FOUND, "Order not found")`. |
| 3 | `TicketOrderService.java` (dòng +318–320 trong `addTickets`):<br>`int fee = ticketPrice * addedTickets;`<br>`if (addedTickets > FULL_PRICE_ADDED_TICKETS) {`<br>`  fee -= ticketPrice * ADDED_TICKET_DISCOUNT_PERCENT / 100;`<br>`}` | Chỉ trừ 15% cho đúng 1 vé thay vì giảm 15% cho tất cả các vé từ vé thứ 3 trở đi. VD đơn `#7` (STANDARD, giá `500.000`) thêm `4` vé: mã lỗi tính `500.000 * 4 - 75.000 = 1.925.000`, sai so với đúng `2 * 500.000 + 2 * 425.000 = 1.850.000` (thu thừa `75.000` VND). | Tính riêng số vé nguyên giá và số vé giảm giá:<br>`int fullCount = Math.min(addedTickets, FULL_PRICE_ADDED_TICKETS);`<br>`int discountedCount = Math.max(0, addedTickets - FULL_PRICE_ADDED_TICKETS);`<br>`int discountedPrice = ticketPrice * (100 - ADDED_TICKET_DISCOUNT_PERCENT) / 100;`<br>`int fee = fullCount * ticketPrice + discountedCount * discountedPrice;` |

---

## 6. Git, phạm vi sửa và build (mục 4.5)

```text
$ git log --oneline
83a9f09 (HEAD -> master) feat: implement payment with TIX10 discount and sales report (4.3)
ebc37fd feat: implement add-tickets with tiered fee and MySQL history (4.2)
6a0baf3 feat: fix pagination, add ticketType filter and order cancellation (4.1)
a33fa41 docs: add project conventions, spec, and implementation plan
399cdcb chore: initial starter-kit
(Sau đó có thêm commit cuối cập nhật submission.md)

$ git diff --stat 399cdcb HEAD
 AGENTS.md                                          |  26 +++
 PLAN.md                                            |  35 ++++
 SPEC.md                                            | 134 +++++++++++++
 .../com/eventtix/controller/ReportController.java  |  25 +++
 .../eventtix/controller/TicketOrderController.java |  35 +++-
 .../java/com/eventtix/dto/AddTicketsRequest.java   |  13 ++
 .../java/com/eventtix/dto/PayOrderRequest.java     |  13 ++
 .../java/com/eventtix/model/TicketAddition.java    |  51 +++++
 .../repository/TicketAdditionRepository.java       |   9 +
 .../com/eventtix/service/TicketOrderService.java   | 223 ++++++++++++++++++++-
 eventtix-orders/frontend/src/App.jsx               | 222 +++++++++++++++++++-
 eventtix-orders/frontend/src/api/ordersApi.js      |  40 +++-
 12 files changed, 811 insertions(+), 15 deletions(-)

$ npm run build (trong eventtix-orders/frontend/)
✓ 32 modules transformed.
dist/index.html                   0.42 kB │ gzip:  0.29 kB
dist/assets/index-BdMQNWu5.css    1.07 kB │ gzip:  0.51 kB
dist/assets/index-D2hZl2N0.js   152.84 kB │ gzip: 48.85 kB
✓ built in 308ms

Nhận xét phạm vi sửa:
Không có tệp nào bị sửa ngoài phạm vi. Các tệp sample-agent.diff, database/init.sql, .env và thư mục build/node_modules không bị chỉnh sửa hay commit vào Git.
```
