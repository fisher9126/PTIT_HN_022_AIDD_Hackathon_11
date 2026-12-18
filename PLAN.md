# Implementation Plan – EventTix Orders

## Step 1: Feature 4.1 – Pagination, Ticket Type Filter, and Cancellation
- **Files:**
  - `backend/.../controller/TicketOrderController.java`: Accept `ticketType`, `page`, `size` as `String` for strict integer validation; add `POST /api/orders/{id}/cancel`.
  - `backend/.../service/TicketOrderService.java`: Fix `totalPages` ceil division, validate `page >= 1` and `1 <= size <= 50`, return empty list when `page > totalPages`, add `ticketType` filter, implement `cancelOrder(id)` (including rescheduled `PAID` rule).
  - `frontend/src/api/ordersApi.js` & `frontend/src/App.jsx`: Add `ticketType` filter dropdown and "Huỷ" button per order.
- **Verification:**
  - `curl` tests: `?size=5&page=5` (returns #21, #22, `totalPages=5`), `?page=0` (`400`), `?ticketType=VIP&status=PAID` (returns #10, #14, #15, #17), `?ticketType=GOLD` (`400`), cancel `PENDING` >= 3 days (`200`), cancel `< 3 days` (`409`), cancel non-existent (`404`).
  - Commit: `feat: fix pagination, add ticketType filter and order cancellation (4.1)`

## Step 2: Feature 4.2 – Add Tickets with Fee and History
- **Files:**
  - `backend/.../model/TicketAddition.java`, `backend/.../repository/TicketAdditionRepository.java`, `backend/.../dto/AddTicketsRequest.java`.
  - `backend/.../service/TicketOrderService.java`: Implement `addTickets(id, addedTickets)` and `getOrderDetail(id)`.
  - `backend/.../controller/TicketOrderController.java`: Add `GET /api/orders/{id}` and `POST /api/orders/{id}/add-tickets`.
  - `frontend/src/api/ordersApi.js` & `frontend/src/App.jsx`: Add "Thêm vé" UI and addition history viewer.
- **Verification:**
  - `curl` tests: add 1–2 tickets, add 3+ tickets (15% off from 3rd ticket), exact capacity, over capacity (`409`), 3rd addition (`409`), invalid `addedTickets` (`400`), event today (`409`), `GET /api/orders/{id}` history check.
  - Commit: `feat: implement add-tickets with tiered fee and MySQL history (4.2)`

## Step 3: Feature 4.3 – Payment with Discount Code and Sales Report
- **Files:**
  - `backend/.../dto/PayOrderRequest.java`, `backend/.../controller/ReportController.java`.
  - `backend/.../service/TicketOrderService.java`: Implement `payOrder(id, discountCode)` and `getSalesReport(from, to)`.
  - `backend/.../controller/TicketOrderController.java`: Add `POST /api/orders/{id}/pay`.
  - `frontend/src/api/ordersApi.js` & `frontend/src/App.jsx`: Add payment action (with discount code input) and Sales Report panel.
- **Verification:**
  - `curl` tests: pay without code, pay with `TIX10` (10% and 150,000 cap), invalid code (`400`), `TIX10` on 1-ticket order (`400`), pay `CANCELLED`/`PAID` (`409`), cancel `PAID` rescheduled order `#3` (`200`, `refundAmount=800000`), sales report valid range & invalid params (`400`).
  - Commit: `feat: implement payment with TIX10 discount and sales report (4.3)`

## Step 4: Full Verification, `sample-agent.diff` Review & Submission
- Re-run `database/init.sql`, start Backend (`./gradlew bootRun` with Java 17), start Frontend (`npm run dev`), run end-to-end UI + API tests, run `npm run build` and `./gradlew test`.
- Document 3 bugs in `sample-agent.diff`, real execution evidence, and git checks in `submission.md`.
- Final commit: `docs: complete submission.md with evidence and diff review`
