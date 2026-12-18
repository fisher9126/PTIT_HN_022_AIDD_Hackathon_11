import { useEffect, useState } from "react";
import { addTickets, cancelOrder, createOrder, fetchEvents, fetchHealth, fetchOrderDetail, fetchOrders, fetchSalesReport, payOrder } from "./api/ordersApi";

const INITIAL_FORM = {
  eventId: "1",
  customerName: "",
  ticketType: "STANDARD",
  quantity: "1",
};

const STATUS_LABELS = {
  PENDING: "Chờ thanh toán",
  PAID: "Đã thanh toán",
  CANCELLED: "Đã huỷ",
};

const money = (value) => `${Number(value || 0).toLocaleString("vi-VN")} VND`;

export default function App() {
  const [today, setToday] = useState("...");
  const [events, setEvents] = useState([]);
  const [orders, setOrders] = useState([]);
  const [paging, setPaging] = useState({ page: 1, totalPages: 0, totalItems: 0 });
  const [form, setForm] = useState(INITIAL_FORM);
  const [filters, setFilters] = useState({ status: "", ticketType: "", page: 1, size: 10 });
  const [banner, setBanner] = useState(null);
  const [selectedOrder, setSelectedOrder] = useState(null);
  const [additionHistory, setAdditionHistory] = useState([]);
  const [addedTicketsInput, setAddedTicketsInput] = useState("1");
  const [discountCodeInput, setDiscountCodeInput] = useState("");
  const [reportRange, setReportRange] = useState({ from: "2026-12-01", to: "2026-12-19" });
  const [salesReport, setSalesReport] = useState(null);

  async function refreshList(nextFilters = filters) {
    try {
      const [healthData, ordersData] = await Promise.all([fetchHealth(), fetchOrders(nextFilters)]);
      setToday(healthData.today);
      setOrders(ordersData.orders);
      setPaging({ page: ordersData.page, totalPages: ordersData.totalPages, totalItems: ordersData.totalItems });
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  useEffect(() => {
    refreshList();
    fetchEvents()
      .then((data) => setEvents(data.events))
      .catch((err) => setBanner({ type: "err", text: err.message }));
  }, []);

  async function handleCreate(event) {
    event.preventDefault();
    try {
      const data = await createOrder({ ...form, eventId: Number(form.eventId), quantity: Number(form.quantity) });
      setBanner({ type: "ok", text: `Đã tạo đơn #${data.order.id}` });
      setForm(INITIAL_FORM);
      await refreshList();
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  function changeFilter(field, value) {
    const next = { ...filters, [field]: value, page: field === "page" ? value : 1 };
    setFilters(next);
    refreshList(next);
  }

  async function handleCancel(order) {
    try {
      const data = await cancelOrder(order.id);
      const refundNote = data.order.refundAmount > 0 ? ` (hoàn ${money(data.order.refundAmount)})` : "";
      setBanner({ type: "ok", text: `Đã huỷ đơn #${order.id}${refundNote}` });
      await refreshList();
      if (selectedOrder?.id === order.id) {
        setSelectedOrder(data.order);
      }
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  async function handleOpenOrderDetail(orderId) {
    try {
      const data = await fetchOrderDetail(orderId);
      setSelectedOrder(data.order);
      setAdditionHistory(data.history || []);
      setAddedTicketsInput("1");
      setDiscountCodeInput("");
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  async function handleAddTickets(event) {
    event.preventDefault();
    if (!selectedOrder) return;
    try {
      const data = await addTickets(selectedOrder.id, Number(addedTicketsInput));
      setSelectedOrder(data.order);
      setAdditionHistory(data.history || []);
      setBanner({ type: "ok", text: `Đã thêm vé cho đơn #${selectedOrder.id}, phí lần này: ${money(data.fee)}` });
      await refreshList();
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  async function handlePayOrder(event) {
    event.preventDefault();
    if (!selectedOrder) return;
    try {
      const data = await payOrder(selectedOrder.id, discountCodeInput);
      setSelectedOrder(data.order);
      setBanner({
        type: "ok",
        text: `Đã thanh toán đơn #${selectedOrder.id}: thực thu ${money(data.order.finalAmount)} (giảm ${money(data.order.discount)})`,
      });
      await refreshList();
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  async function handleLoadReport(event) {
    event.preventDefault();
    try {
      const data = await fetchSalesReport(reportRange.from, reportRange.to);
      setSalesReport(data);
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  return (
    <div>
      <h1>EventTix</h1>
      <div className="meta">Quản lý đơn vé sự kiện · Ngày hệ thống: {today}</div>

      {banner && <div className={`banner ${banner.type}`}>{banner.text}</div>}

      <div className="card">
        <h3>Tạo đơn vé</h3>
        <form className="form-grid" onSubmit={handleCreate}>
          <select value={form.eventId} onChange={(e) => setForm({ ...form, eventId: e.target.value })}>
            {events.map((item) => (
              <option key={item.id} value={item.id}>
                {item.name} ({item.eventDate})
              </option>
            ))}
          </select>
          <input
            placeholder="Tên khách"
            value={form.customerName}
            onChange={(e) => setForm({ ...form, customerName: e.target.value })}
          />
          <span />
          <select value={form.ticketType} onChange={(e) => setForm({ ...form, ticketType: e.target.value })}>
            <option value="STANDARD">STANDARD</option>
            <option value="VIP">VIP</option>
          </select>
          <label>
            Số vé <input type="number" min="1" max="6" value={form.quantity} onChange={(e) => setForm({ ...form, quantity: e.target.value })} />
          </label>
          <button type="submit">Tạo đơn</button>
        </form>
      </div>

      <div className="card">
        <div className="filter-row">
          <select value={filters.status} onChange={(e) => changeFilter("status", e.target.value)}>
            <option value="">Tất cả trạng thái</option>
            {Object.entries(STATUS_LABELS).map(([value, label]) => (
              <option key={value} value={value}>{label}</option>
            ))}
          </select>
          <select value={filters.ticketType} onChange={(e) => changeFilter("ticketType", e.target.value)}>
            <option value="">Tất cả loại vé</option>
            <option value="STANDARD">STANDARD</option>
            <option value="VIP">VIP</option>
          </select>
          <label>
            Số đơn mỗi trang{" "}
            <select value={filters.size} onChange={(e) => changeFilter("size", Number(e.target.value))}>
              <option value={5}>5</option>
              <option value={10}>10</option>
              <option value={20}>20</option>
            </select>
          </label>
        </div>
        <table>
          <thead>
            <tr>
              <th>ID</th><th>Sự kiện</th><th>Ngày</th><th>Khách</th><th>Loại vé</th><th>Số vé</th><th>Tạm tính</th><th>Trạng thái</th><th>Thao tác</th>
            </tr>
          </thead>
          <tbody>
            {orders.map((order) => (
              <tr key={order.id}>
                <td>{order.id}</td>
                <td>{order.event?.name}{order.event?.rescheduled ? " (Đổi giờ)" : ""}</td>
                <td>{order.event?.eventDate}</td>
                <td>{order.customerName}</td>
                <td>{order.ticketType}</td>
                <td>{order.quantity}</td>
                <td>{money(order.ticketAmount + order.addedFee)}</td>
                <td>{STATUS_LABELS[order.status] || order.status}</td>
                <td>
                  <button
                    className="secondary"
                    onClick={() => handleOpenOrderDetail(order.id)}
                  >
                    Thêm vé / Lịch sử
                  </button>
                  <button
                    className="secondary"
                    disabled={order.status === "CANCELLED"}
                    onClick={() => handleCancel(order)}
                  >
                    Huỷ
                  </button>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
        <div className="filter-row pager">
          <button className="secondary" disabled={paging.page <= 1} onClick={() => changeFilter("page", paging.page - 1)}>
            Trang trước
          </button>
          <span>
            Trang {paging.page}/{paging.totalPages} · {paging.totalItems} đơn
          </span>
          <button className="secondary" disabled={paging.page >= paging.totalPages} onClick={() => changeFilter("page", paging.page + 1)}>
            Trang sau
          </button>
        </div>
      </div>

      {selectedOrder && (
        <div className="card">
          <div className="filter-row" style={{ justifyContent: "space-between", alignItems: "center" }}>
            <h3 style={{ margin: 0 }}>
              Chi tiết đơn #{selectedOrder.id} – {selectedOrder.customerName} ({selectedOrder.ticketType})
            </h3>
            <button className="secondary" onClick={() => setSelectedOrder(null)}>Đóng</button>
          </div>
          <p className="meta" style={{ marginTop: 8 }}>
            Trạng thái: <strong>{STATUS_LABELS[selectedOrder.status] || selectedOrder.status}</strong> ·
            Số vé: <strong>{selectedOrder.quantity}</strong> ·
            Số lần thêm: <strong>{selectedOrder.addCount}/2</strong> ·
            Tiền vé gốc: <strong>{money(selectedOrder.ticketAmount)}</strong> ·
            Phí thêm vé: <strong>{money(selectedOrder.addedFee)}</strong>
            {selectedOrder.status === "PAID" && (
              <>
                {" "}· Mã: <strong>{selectedOrder.discountCode || "Không"}</strong> ·
                Giảm: <strong>{money(selectedOrder.discount)}</strong> ·
                Thực thu: <strong>{money(selectedOrder.finalAmount)}</strong> ·
                Ngày TT: <strong>{selectedOrder.paidDate}</strong>
              </>
            )}
            {selectedOrder.refundAmount > 0 && (
              <> · Hoàn tiền: <strong>{money(selectedOrder.refundAmount)}</strong></>
            )}
          </p>

          {selectedOrder.status === "PENDING" && (
            <div className="filter-row" style={{ flexWrap: "wrap", alignItems: "center" }}>
              <form className="filter-row" style={{ marginBottom: 0 }} onSubmit={handleAddTickets}>
                <label>
                  Số vé thêm (1–6){" "}
                  <input
                    type="number"
                    min="1"
                    max="6"
                    value={addedTicketsInput}
                    onChange={(e) => setAddedTicketsInput(e.target.value)}
                  />
                </label>
                <button type="submit">Thêm vé</button>
              </form>

              <form className="filter-row" style={{ marginBottom: 0 }} onSubmit={handlePayOrder}>
                <input
                  placeholder="Mã giảm giá (VD: TIX10)"
                  value={discountCodeInput}
                  onChange={(e) => setDiscountCodeInput(e.target.value)}
                />
                <button type="submit">Thanh toán</button>
              </form>
            </div>
          )}

          <h4>Lịch sử thêm vé</h4>
          {additionHistory.length === 0 ? (
            <p className="meta">Chưa có lần thêm vé nào được ghi nhận.</p>
          ) : (
            <table>
              <thead>
                <tr>
                  <th>Lần</th><th>Ngày thêm</th><th>Trước</th><th>Thêm</th><th>Sau</th><th>Phí</th>
                </tr>
              </thead>
              <tbody>
                {additionHistory.map((item, idx) => (
                  <tr key={item.id}>
                    <td>{idx + 1}</td>
                    <td>{item.createdAt}</td>
                    <td>{item.oldQuantity}</td>
                    <td>+{item.addedTickets}</td>
                    <td>{item.newQuantity}</td>
                    <td>{money(item.fee)}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          )}
        </div>
      )}

      <div className="card">
        <h3>Báo cáo bán vé</h3>
        <form className="filter-row" style={{ alignItems: "center" }} onSubmit={handleLoadReport}>
          <label>
            Từ ngày{" "}
            <input
              type="date"
              value={reportRange.from}
              onChange={(e) => setReportRange({ ...reportRange, from: e.target.value })}
            />
          </label>
          <label>
            Đến ngày{" "}
            <input
              type="date"
              value={reportRange.to}
              onChange={(e) => setReportRange({ ...reportRange, to: e.target.value })}
            />
          </label>
          <button type="submit">Xem báo cáo</button>
        </form>
        {salesReport && (
          <table>
            <thead>
              <tr>
                <th>Khoảng ngày</th><th>Số đơn đã thanh toán</th><th>Số đơn dùng mã</th><th>Tỷ lệ dùng mã</th><th>Doanh thu</th>
              </tr>
            </thead>
            <tbody>
              <tr>
                <td>{salesReport.from} → {salesReport.to}</td>
                <td>{salesReport.paidOrders}</td>
                <td>{salesReport.discountedOrders}</td>
                <td>{salesReport.discountRate}%</td>
                <td>{money(salesReport.revenue)}</td>
              </tr>
            </tbody>
          </table>
        )}
      </div>
    </div>
  );
}
