import { useEffect, useState } from "react";

const INITIAL_FORM = {
  petName: "",
  ownerName: "",
  kennelType: "SMALL",
  checkInDate: "2026-12-24",
  nights: 2,
};

function formatVnd(value) {
  if (value === null || value === undefined) return "-";
  return `${Number(value).toLocaleString("vi-VN")} VND`;
}

async function parseJsonSafe(res) {
  const text = await res.text();
  try {
    return text ? JSON.parse(text) : {};
  } catch {
    return { error: text || `HTTP ${res.status}` };
  }
}

export default function App() {
  const [today, setToday] = useState("...");
  const [stays, setStays] = useState([]);
  const [loadingStays, setLoadingStays] = useState(false);

  const [form, setForm] = useState(INITIAL_FORM);
  const [statusFilter, setStatusFilter] = useState("");
  const [petNameFilter, setPetNameFilter] = useState("");

  const [rescheduleTarget, setRescheduleTarget] = useState(null);
  const [newRescheduleDate, setNewRescheduleDate] = useState("2026-12-27");

  const [completeTarget, setCompleteTarget] = useState(null);
  const [loyaltyCode, setLoyaltyCode] = useState("");

  const [historyStay, setHistoryStay] = useState(null);
  const [historyLogs, setHistoryLogs] = useState([]);

  const [reportDate, setReportDate] = useState("2026-12-26");
  const [report, setReport] = useState(null);

  const [banner, setBanner] = useState(null);

  async function loadStays(petName = petNameFilter, status = statusFilter) {
    setLoadingStays(true);
    try {
      const params = new URLSearchParams();
      if (petName.trim()) params.set("petName", petName);
      if (status) params.set("status", status);
      const query = params.toString() ? `?${params.toString()}` : "";
      const res = await fetch(`/api/stays${query}`);
      const data = await parseJsonSafe(res);
      if (!res.ok) {
        setBanner({ type: "err", text: data.error || "Không tải được danh sách đơn." });
        return;
      }
      setStays(Array.isArray(data) ? data : []);
    } catch {
      setBanner({ type: "err", text: "Lỗi kết nối khi tải danh sách đơn." });
    } finally {
      setLoadingStays(false);
    }
  }

  async function loadReport(dateValue = reportDate) {
    try {
      const params = new URLSearchParams();
      if (dateValue) params.set("date", dateValue);
      const res = await fetch(`/api/reports/daily?${params.toString()}`);
      const data = await parseJsonSafe(res);
      if (!res.ok) {
        setBanner({ type: "err", text: data.error || "Không tải được báo cáo ngày." });
        return;
      }
      setReport(data);
    } catch {
      setBanner({ type: "err", text: "Lỗi kết nối khi tải báo cáo ngày." });
    }
  }

  useEffect(() => {
    fetch("/api/health")
      .then((res) => res.json())
      .then((data) => setToday(data.today || "2026-12-20"))
      .catch(() =>
        setBanner({ type: "err", text: "Chưa kết nối được Backend tại cổng 8080." })
      );
    loadStays("", "");
    loadReport("2026-12-26");
  }, []);

  async function handleCreateStay(e) {
    e.preventDefault();
    setBanner(null);
    try {
      const res = await fetch("/api/stays", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({
          petName: form.petName,
          ownerName: form.ownerName,
          kennelType: form.kennelType,
          checkInDate: form.checkInDate,
          nights: Number(form.nights),
        }),
      });
      const data = await parseJsonSafe(res);
      if (!res.ok) {
        setBanner({ type: "err", text: data.error || "Tạo đơn thất bại." });
        return;
      }
      setBanner({
        type: "ok",
        text: `Đã tạo đơn #${data.id} cho ${data.petName} (${formatVnd(data.totalPrice)}).`,
      });
      setForm({ ...INITIAL_FORM });
      await loadStays();
      await loadReport();
    } catch {
      setBanner({ type: "err", text: "Lỗi kết nối khi tạo đơn." });
    }
  }

  async function handleCancelStay(stay) {
    setBanner(null);
    try {
      const res = await fetch(`/api/stays/${stay.id}/cancel`, { method: "POST" });
      const data = await parseJsonSafe(res);
      if (!res.ok) {
        setBanner({ type: "err", text: data.error || "Huỷ đơn thất bại." });
        return;
      }
      setBanner({ type: "ok", text: `Đã huỷ đơn #${stay.id} (${stay.petName}).` });
      await loadStays();
      await loadReport();
    } catch {
      setBanner({ type: "err", text: "Lỗi kết nối khi huỷ đơn." });
    }
  }

  async function handleRescheduleSubmit(e) {
    e.preventDefault();
    if (!rescheduleTarget) return;
    setBanner(null);
    try {
      const res = await fetch(`/api/stays/${rescheduleTarget.id}/reschedule`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ newDate: newRescheduleDate }),
      });
      const data = await parseJsonSafe(res);
      if (!res.ok) {
        setBanner({ type: "err", text: data.error || "Đổi lịch thất bại." });
        return;
      }
      setBanner({
        type: "ok",
        text: `Đã đổi lịch đơn #${data.stay.id} sang ${data.stay.checkInDate}. Phí đổi lần này: ${formatVnd(data.fee)}.`,
      });
      setHistoryStay(data.stay);
      setHistoryLogs(data.history || []);
      setRescheduleTarget(null);
      await loadStays();
      await loadReport();
    } catch {
      setBanner({ type: "err", text: "Lỗi kết nối khi đổi lịch." });
    }
  }

  async function handleViewHistory(stay) {
    setBanner(null);
    try {
      const res = await fetch(`/api/stays/${stay.id}/reschedules`);
      const data = await parseJsonSafe(res);
      if (!res.ok) {
        setBanner({ type: "err", text: data.error || "Không tải được lịch sử đổi lịch." });
        return;
      }
      setHistoryStay(stay);
      setHistoryLogs(Array.isArray(data) ? data : []);
    } catch {
      setBanner({ type: "err", text: "Lỗi kết nối khi tải lịch sử đổi lịch." });
    }
  }

  async function handleCompleteSubmit(e) {
    e.preventDefault();
    if (!completeTarget) return;
    setBanner(null);
    try {
      const res = await fetch(`/api/stays/${completeTarget.id}/complete`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ loyaltyCode }),
      });
      const data = await parseJsonSafe(res);
      if (!res.ok) {
        setBanner({ type: "err", text: data.error || "Hoàn tất đơn thất bại." });
        return;
      }
      setBanner({
        type: "ok",
        text: `Đã hoàn tất đơn #${data.id}. Giảm giá: ${formatVnd(data.discount)} | Thực thu: ${formatVnd(data.finalAmount)}.`,
      });
      setCompleteTarget(null);
      setLoyaltyCode("");
      await loadStays();
      await loadReport();
    } catch {
      setBanner({ type: "err", text: "Lỗi kết nối khi hoàn tất đơn." });
    }
  }

  return (
    <div>
      <h1>PawCare - Quản lý lịch lưu trú thú cưng</h1>
      <div className="meta">Ngày hệ thống (TODAY): {today}</div>

      {banner && <div className={`banner ${banner.type}`}>{banner.text}</div>}

      <div className="card">
        <h3>Tạo đơn lưu trú mới</h3>
        <form className="form-grid" onSubmit={handleCreateStay}>
          <input
            placeholder="Tên thú cưng"
            value={form.petName}
            onChange={(e) => setForm({ ...form, petName: e.target.value })}
            required
          />
          <input
            placeholder="Tên chủ nuôi"
            value={form.ownerName}
            onChange={(e) => setForm({ ...form, ownerName: e.target.value })}
            required
          />
          <select
            value={form.kennelType}
            onChange={(e) => setForm({ ...form, kennelType: e.target.value })}
          >
            <option value="SMALL">Chuồng SMALL (200.000/đêm)</option>
            <option value="LARGE">Chuồng LARGE (250.000/đêm)</option>
          </select>
          <input
            type="date"
            value={form.checkInDate}
            onChange={(e) => setForm({ ...form, checkInDate: e.target.value })}
            required
          />
          <input
            type="number"
            min="1"
            max="30"
            value={form.nights}
            onChange={(e) => setForm({ ...form, nights: e.target.value })}
            required
          />
          <button type="submit">Đặt lịch</button>
        </form>
      </div>

      <div className="card">
        <h3>Danh sách đơn lưu trú</h3>
        <div className="filter-row">
          <input
            placeholder="Tìm theo tên thú cưng..."
            value={petNameFilter}
            onChange={(e) => setPetNameFilter(e.target.value)}
          />
          <select value={statusFilter} onChange={(e) => setStatusFilter(e.target.value)}>
            <option value="">Tất cả trạng thái</option>
            <option value="BOOKED">BOOKED</option>
            <option value="CANCELLED">CANCELLED</option>
            <option value="COMPLETED">COMPLETED</option>
          </select>
          <button type="button" onClick={() => loadStays(petNameFilter, statusFilter)}>
            Lọc
          </button>
          <button
            type="button"
            className="secondary"
            onClick={() => {
              setPetNameFilter("");
              setStatusFilter("");
              loadStays("", "");
            }}
          >
            Đặt lại
          </button>
        </div>

        <table>
          <thead>
            <tr>
              <th>ID</th>
              <th>Thú cưng</th>
              <th>Chủ nuôi</th>
              <th>Chuồng</th>
              <th>Ngày nhận</th>
              <th>Số đêm</th>
              <th>Tổng tiền</th>
              <th>Phí đổi</th>
              <th>Số lần đổi</th>
              <th>Giảm giá / Thực thu</th>
              <th>Trạng thái</th>
              <th>Thao tác</th>
            </tr>
          </thead>
          <tbody>
            {loadingStays ? (
              <tr>
                <td colSpan="12">Đang tải dữ liệu...</td>
              </tr>
            ) : stays.length === 0 ? (
              <tr>
                <td colSpan="12">Không có đơn lưu trú nào phù hợp.</td>
              </tr>
            ) : (
              stays.map((stay) => (
                <tr key={stay.id}>
                  <td>{stay.id}</td>
                  <td>{stay.petName}</td>
                  <td>{stay.ownerName}</td>
                  <td>{stay.kennelType}</td>
                  <td>{stay.checkInDate}</td>
                  <td>{stay.nights}</td>
                  <td>{formatVnd(stay.totalPrice)}</td>
                  <td>{formatVnd(stay.totalFee || 0)}</td>
                  <td>{stay.rescheduleCount || 0}</td>
                  <td>
                    {stay.status === "COMPLETED"
                      ? `${formatVnd(stay.discount || 0)} / ${formatVnd(stay.finalAmount)}`
                      : "-"}
                  </td>
                  <td>
                    <span className={`badge ${stay.status.toLowerCase()}`}>{stay.status}</span>
                  </td>
                  <td className="actions-cell">
                    {stay.status === "BOOKED" && (
                      <>
                        <button
                          type="button"
                          className="secondary"
                          onClick={() => {
                            setRescheduleTarget(stay);
                            setNewRescheduleDate(stay.checkInDate);
                            setCompleteTarget(null);
                          }}
                        >
                          Đổi lịch
                        </button>
                        <button
                          type="button"
                          className="success"
                          onClick={() => {
                            setCompleteTarget(stay);
                            setLoyaltyCode("");
                            setRescheduleTarget(null);
                          }}
                        >
                          Hoàn tất
                        </button>
                        <button
                          type="button"
                          onClick={() => handleCancelStay(stay)}
                        >
                          Huỷ
                        </button>
                      </>
                    )}
                    <button
                      type="button"
                      className="secondary"
                      onClick={() => handleViewHistory(stay)}
                    >
                      Lịch sử
                    </button>
                  </td>
                </tr>
              ))
            )}
          </tbody>
        </table>

        {rescheduleTarget && (
          <form className="subpanel" onSubmit={handleRescheduleSubmit}>
            <h4>
              Đổi ngày nhận chuồng cho đơn #{rescheduleTarget.id} ({rescheduleTarget.petName} - ngày
              cũ: {rescheduleTarget.checkInDate})
            </h4>
            <div className="filter-row">
              <input
                type="date"
                value={newRescheduleDate}
                onChange={(e) => setNewRescheduleDate(e.target.value)}
                required
              />
              <button type="submit">Xác nhận đổi lịch</button>
              <button
                type="button"
                className="secondary"
                onClick={() => setRescheduleTarget(null)}
              >
                Đóng
              </button>
            </div>
          </form>
        )}

        {completeTarget && (
          <form className="subpanel" onSubmit={handleCompleteSubmit}>
            <h4>
              Hoàn tất đơn #{completeTarget.id} ({completeTarget.petName} - {completeTarget.nights}{" "}
              đêm)
            </h4>
            <div className="filter-row">
              <input
                placeholder="Mã ưu đãi (VD: PAW10, để trống nếu không có)"
                value={loyaltyCode}
                onChange={(e) => setLoyaltyCode(e.target.value)}
              />
              <button type="submit" className="success">
                Xác nhận thanh toán
              </button>
              <button
                type="button"
                className="secondary"
                onClick={() => setCompleteTarget(null)}
              >
                Đóng
              </button>
            </div>
          </form>
        )}

        {historyStay && (
          <div className="subpanel">
            <div className="subpanel-header">
              <h4>
                Lịch sử đổi lịch của đơn #{historyStay.id} ({historyStay.petName})
              </h4>
              <button
                type="button"
                className="secondary"
                onClick={() => {
                  setHistoryStay(null);
                  setHistoryLogs([]);
                }}
              >
                Đóng
              </button>
            </div>
            {historyLogs.length === 0 ? (
              <p className="muted">Đơn này chưa có lần đổi lịch nào.</p>
            ) : (
              <table>
                <thead>
                  <tr>
                    <th>Lần</th>
                    <th>Ngày cũ</th>
                    <th>Ngày mới</th>
                    <th>Báo trước (ngày)</th>
                    <th>Phí đổi</th>
                    <th>Ngày thực hiện</th>
                  </tr>
                </thead>
                <tbody>
                  {historyLogs.map((log, idx) => (
                    <tr key={log.id}>
                      <td>{idx + 1}</td>
                      <td>{log.oldDate}</td>
                      <td>{log.newDate}</td>
                      <td>{log.daysBefore}</td>
                      <td>{formatVnd(log.fee)}</td>
                      <td>{log.rescheduledAt}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            )}
          </div>
        )}
      </div>

      <div className="card">
        <h3>Báo cáo công suất và doanh thu theo ngày</h3>
        <div className="filter-row">
          <input
            type="date"
            value={reportDate}
            onChange={(e) => setReportDate(e.target.value)}
          />
          <button type="button" onClick={() => loadReport(reportDate)}>
            Xem báo cáo
          </button>
        </div>

        {report && (
          <div className="report-grid">
            <div className="stat-box">
              <div className="stat-label">Chuồng SMALL ({report.date})</div>
              <div className="stat-value">
                Đã dùng: {report.smallCapacity.used}/{report.smallCapacity.maxCapacity} | Còn trống:{" "}
                {report.smallCapacity.remaining}
              </div>
            </div>
            <div className="stat-box">
              <div className="stat-label">Chuồng LARGE ({report.date})</div>
              <div className="stat-value">
                Đã dùng: {report.largeCapacity.used}/{report.largeCapacity.maxCapacity} | Còn trống:{" "}
                {report.largeCapacity.remaining}
              </div>
            </div>
            <div className="stat-box">
              <div className="stat-label">Số đơn COMPLETED</div>
              <div className="stat-value">{report.completedCount}</div>
            </div>
            <div className="stat-box">
              <div className="stat-label">Doanh thu gốc (totalPrice)</div>
              <div className="stat-value">{formatVnd(report.baseRevenue)}</div>
            </div>
            <div className="stat-box">
              <div className="stat-label">Tổng phí đổi lịch (totalFee)</div>
              <div className="stat-value">{formatVnd(report.totalRescheduleFee)}</div>
            </div>
            <div className="stat-box">
              <div className="stat-label">Tổng giảm giá (discount)</div>
              <div className="stat-value">{formatVnd(report.totalDiscount)}</div>
            </div>
            <div className="stat-box highlight">
              <div className="stat-label">Doanh thu thực thu (finalAmount)</div>
              <div className="stat-value">{formatVnd(report.netRevenue)}</div>
            </div>
          </div>
        )}
      </div>
    </div>
  );
}
