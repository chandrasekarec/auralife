"use client";

import { useCallback, useEffect, useMemo, useState, type FormEvent } from "react";
import {
  Activity, BarChart3, Download, IndianRupee, Search, SlidersHorizontal,
} from "lucide-react";
import { adminDownload, adminRequest } from "../../lib/api";
import { todayInIndia } from "../../lib/time";
import "./financial-analytics-workspace.css";

type FinancialSummary = {
  totalRevenue: number;
  totalCollected: number;
  outstandingPayments: number;
  partiallyPaidAmount: number;
  pendingPayments: number;
  totalRefunds: number;
  totalExpenses: number;
  netProfit: number;
  netCashFlow: number;
  cashOutflows: number;
  accrualRevenue: number;
  accrualExpenses: number;
  accrualProfit: number;
  growthPercent: number | null;
  overdueCount: number;
  pendingInvoiceCount: number;
};

type TrendPoint = {
  period: string;
  revenue: number;
  refunds: number;
  expenses: number;
  netRevenue: number;
  profit: number;
};

type FinancialDashboard = {
  summary: FinancialSummary;
  periods: Record<string, FinancialSummary>;
  trends: Record<string, TrendPoint[]>;
  revenueByPackage: Array<{ packageId: string; packageName: string; revenue: number }>;
  revenueByServiceType: Array<{ serviceType: string; revenue: number }>;
  revenueByCustomerType: Array<{ customerType: string; revenue: number }>;
  paymentStatus: Array<{ status: string; count: number; amount: number }>;
  outstanding: { outstanding: number; overdueCount: number; partialCount: number };
  activePackages: { activeCount: number; purchaseAmount: number; outstandingBalance: number };
  refunds: { requests: number; pending: number; approved: number; completed: number; rejected: number; totalRefunds: number };
  expenses: { approved: number; paid: number; totalCount: number; categories: Array<{ category: string; amount: number; count: number }> };
  healerPayouts: {
    applicablePayout: number;
    pendingPayout: number;
    paidPayout: number;
    healers: Array<{
      healerId: string;
      healerName: string;
      assignedSessions: number;
      completedSessions: number;
      pendingPayout: number;
      paidPayout: number;
    }>;
  };
};

type Transaction = {
  transactionId: string;
  customerId: string;
  customerName: string;
  invoiceId: string | null;
  invoiceNumber: string | null;
  bookingId: string | null;
  bookingReference: string | null;
  packageId: string | null;
  packageName: string | null;
  paymentDate: string;
  paymentMethod: string;
  amount: number;
  currency: string;
  status: string;
  reference: string;
  transactionReference: string | null;
};

type OutstandingRow = {
  invoiceId: string;
  invoiceNumber: string;
  customerId: string;
  customerName: string;
  packageId: string | null;
  invoiceDate: string;
  dueDate: string | null;
  totalAmount: number;
  paidAmount: number;
  outstandingAmount: number;
  status: string;
  overdueDays: number;
  followUpStatus: string;
  nextFollowUpAt: string | null;
  notes: string | null;
  partialPaymentHistory: Array<{
    paymentId: string;
    amount: number;
    status: string;
    reference: string;
    transactionReference: string;
    paidAt: string | null;
  }>;
};

type PackageRow = {
  packageId: string;
  customerId: string;
  customerName: string;
  packageName: string;
  status: string;
  sessionType: string;
  purchaseAmount: number;
  amountCollected: number;
  outstandingBalance: number;
  sessionsIncluded: number;
  sessionsCompleted: number;
  remainingSessions: number;
  startsOn: string;
  expiryDate: string | null;
  renewalAmount: number;
};

type RefundRow = {
  id: string;
  customerName: string;
  invoiceNumber: string | null;
  paymentReference: string;
  amount: number;
  reason: string;
  status: string;
  refundReference: string | null;
  requestedAt: string;
  completedAt: string | null;
  history: Array<{ action: string; previousValue: string | null; newValue: string | null; result: string; createdAt: string }>;
};

type ExpenseRow = {
  id: string;
  category: string;
  description: string;
  amount: number;
  expenseDate: string;
  paymentMethod: string;
  paymentStatus: string;
  documentReference: string | null;
  approvalStatus: string;
  requestedByEmail: string;
  approvedByEmail: string | null;
  approvalHistory: Array<{ fromStatus: string | null; toStatus: string; reason: string; actorEmail: string; createdAt: string }>;
};

const REPORT_TYPES = [
  "DAILY_FINANCIAL_SUMMARY",
  "MONTHLY_REVENUE_REPORT",
  "ANNUAL_FINANCIAL_REPORT",
  "CUSTOMER_PAYMENT_LEDGER",
  "OUTSTANDING_RECEIVABLES",
  "PACKAGE_REVENUE",
  "REFUND",
  "HEALER_PAYOUT",
  "EXPENSE",
  "PROFIT_LOSS",
  "CASH_FLOW",
] as const;

const TABS = ["Overview", "Transactions", "Outstanding", "Packages", "Refunds", "Expenses", "Payouts", "Reports"] as const;
type Tab = (typeof TABS)[number];

function rupees(value: unknown) {
  return `₹${Number(value || 0).toLocaleString("en-IN", {
    minimumFractionDigits: 2,
    maximumFractionDigits: 2,
  })}`;
}

function statusTone(status: string) {
  const value = status.toLowerCase();
  if (["paid", "approved", "completed", "active", "resolved", "processing"].includes(value)) return "green";
  if (["pending", "pending_approval", "partially_paid", "promise_to_pay", "contacted"].includes(value)) return "amber";
  if (["failed", "rejected", "cancelled", "overdue", "disputed"].includes(value)) return "rose";
  return "neutral";
}

function periodBounds(period: "today" | "week" | "month" | "quarter" | "year") {
  const today = todayInIndia();
  const date = new Date(`${today}T00:00:00Z`);
  const start = new Date(date);
  if (period === "week") {
    const day = date.getUTCDay();
    start.setUTCDate(date.getUTCDate() - ((day + 6) % 7));
  } else if (period === "month") {
    start.setUTCDate(1);
  } else if (period === "quarter") {
    start.setUTCMonth(Math.floor(date.getUTCMonth() / 3) * 3, 1);
  } else if (period === "year") {
    start.setUTCMonth(0, 1);
  }
  return { from: start.toISOString().slice(0, 10), to: today };
}

function MetricCard({ label, value, detail, warning = false }: {
  label: string;
  value: string;
  detail: string;
  warning?: boolean;
}) {
  return (
    <article className={`financial-metric ${warning ? "warning" : ""}`}>
      <span>{label}</span>
      <strong>{value}</strong>
      <small>{detail}</small>
    </article>
  );
}

function TrendChart({
  data,
  title,
  metric = "netRevenue",
  onDrill,
}: {
  data: TrendPoint[];
  title: string;
  metric?: "netRevenue" | "profit";
  onDrill: (period: string) => void;
}) {
  const values = data.map((item) => Number(item[metric] || 0));
  const max = Math.max(...values, 1);
  const min = Math.min(...values, 0);
  const range = Math.max(max - min, 1);
  const points = values.map((value, index) => {
    const x = data.length <= 1 ? 300 : 24 + (index * 552) / (data.length - 1);
    const y = 190 - ((value - min) / range) * 150;
    return { x, y, value, period: data[index]?.period ?? "" };
  });
  const path = points.map((point, index) => `${index === 0 ? "M" : "L"} ${point.x} ${point.y}`).join(" ");
  return (
    <section className="financial-chart-card">
      <div className="financial-chart-head"><div><span>REVENUE TREND</span><h3>{title}</h3></div><Activity size={18}/></div>
      {data.length ? (
        <svg viewBox="0 0 600 220" role="img" aria-label={`${title} net revenue trend`}>
          {[40, 90, 140, 190].map((y) => <line key={y} x1="24" y1={y} x2="576" y2={y} className="financial-grid-line"/>)}
          <path d={path} className="financial-trend-area"/>
          <path d={path} className="financial-trend-line"/>
          {points.map((point) => (
            <circle key={point.period} cx={point.x} cy={point.y} r="5" className="financial-trend-dot"
              onClick={() => onDrill(point.period)}><title>{point.period}: {rupees(point.value)}</title></circle>
          ))}
        </svg>
      ) : <p className="financial-empty">No persisted revenue records for this period.</p>}
      <div className="financial-chart-foot"><span>Click a point to drill into that period</span><strong>{rupees(values.at(-1) ?? 0)}</strong></div>
    </section>
  );
}

function BarBreakdown({
  title,
  items,
  labelKey,
  valueKey = "revenue",
  onDrill,
}: {
  title: string;
  items: Array<Record<string, unknown>>;
  labelKey: string;
  valueKey?: string;
  onDrill: (label: string) => void;
}) {
  const max = Math.max(...items.map((item) => Number(item[valueKey] || 0)), 1);
  return (
    <section className="financial-chart-card">
      <div className="financial-chart-head"><div><span>BREAKDOWN</span><h3>{title}</h3></div><BarChart3 size={18}/></div>
      <div className="financial-bars">
        {items.map((item, index) => {
          const label = String(item[labelKey] || "Other");
          const value = Number(item[valueKey] || 0);
          return (
            <button key={`${label}-${index}`} onClick={() => onDrill(label)} title={`Drill into ${label}`}>
              <span>{label}</span><i><b style={{ width: `${Math.max(3, (value / max) * 100)}%` }}/></i><strong>{rupees(value)}</strong>
            </button>
          );
        })}
      </div>
      {!items.length && <p className="financial-empty">No persisted revenue records.</p>}
    </section>
  );
}

export function FinancialAnalyticsWorkspace() {
  const [dashboard, setDashboard] = useState<FinancialDashboard | null>(null);
  const [transactions, setTransactions] = useState<Transaction[]>([]);
  const [outstanding, setOutstanding] = useState<{
    rows: OutstandingRow[];
    summary: Record<string, unknown>;
    customerBalances: Array<{ customerId: string; customerName: string; outstanding: number }>;
  } | null>(null);
  const [packages, setPackages] = useState<PackageRow[]>([]);
  const [refunds, setRefunds] = useState<{ items: RefundRow[] } | null>(null);
  const [expenses, setExpenses] = useState<ExpenseRow[]>([]);
  const [tab, setTab] = useState<Tab>("Overview");
  const [period, setPeriod] = useState<"today" | "week" | "month" | "quarter" | "year" | "custom">("month");
  const [from, setFrom] = useState("");
  const [to, setTo] = useState(todayInIndia());
  const [search, setSearch] = useState("");
  const [status, setStatus] = useState("");
  const [method, setMethod] = useState("");
  const [outstandingCustomer, setOutstandingCustomer] = useState("");
  const [outstandingPackage, setOutstandingPackage] = useState("");
  const [outstandingStatus, setOutstandingStatus] = useState("");
  const [trendType, setTrendType] = useState("daily");
  const [expenseDraft, setExpenseDraft] = useState({
    category: "OPERATING",
    description: "",
    amount: "",
    expenseDate: todayInIndia(),
    paymentMethod: "BANK_TRANSFER",
    paymentStatus: "PAID",
    documentReference: "",
  });
  const [reportType, setReportType] = useState<(typeof REPORT_TYPES)[number]>("DAILY_FINANCIAL_SUMMARY");
  const [reportFormat, setReportFormat] = useState("CSV");
  const [error, setError] = useState("");
  const [notice, setNotice] = useState("");
  const [busy, setBusy] = useState(false);

  const range = useMemo(() => {
    if (period === "custom") return { from, to };
    return periodBounds(period);
  }, [period, from, to]);

  const load = useCallback(async () => {
    setError("");
    const params = new URLSearchParams();
    if (range.from) params.set("from", range.from);
    if (range.to) params.set("to", range.to);
    const query = params.toString();
    const transactionParams = new URLSearchParams(params);
    if (search) transactionParams.set("search", search);
    if (status) transactionParams.set("status", status);
    if (method) transactionParams.set("method", method);
    const outstandingParams = new URLSearchParams(params);
    if (outstandingCustomer) outstandingParams.set("customerId", outstandingCustomer);
    if (outstandingPackage) outstandingParams.set("packageId", outstandingPackage);
    if (outstandingStatus) outstandingParams.set("status", outstandingStatus);
    try {
      const [dashboardData, transactionData, outstandingData, packageData, refundData, expenseData] =
        await Promise.all([
          adminRequest<FinancialDashboard>(`/admin/financial-analytics/dashboard${query ? `?${query}` : ""}`),
          adminRequest<Transaction[]>(`/admin/financial-analytics/transactions?${transactionParams.toString()}`),
          adminRequest<{ rows: OutstandingRow[]; summary: Record<string, unknown>; customerBalances: Array<{ customerId: string; customerName: string; outstanding: number }> }>(`/admin/financial-analytics/outstanding${outstandingParams.size ? `?${outstandingParams.toString()}` : ""}`),
          adminRequest<PackageRow[]>(`/admin/financial-analytics/packages${query ? `?${query}` : ""}`),
          adminRequest<{ items: RefundRow[] }>(`/admin/financial-analytics/refunds${query ? `?${query}` : ""}`),
          adminRequest<ExpenseRow[]>(`/admin/financial-analytics/expenses${query ? `?${query}` : ""}`),
        ]);
      setDashboard(dashboardData);
      setTransactions(transactionData);
      setOutstanding(outstandingData);
      setPackages(packageData);
      setRefunds(refundData);
      setExpenses(expenseData);
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "Financial analytics could not be loaded.");
    }
  }, [range, search, status, method, outstandingCustomer, outstandingPackage, outstandingStatus]);

  useEffect(() => {
    const timeout = window.setTimeout(() => { void load(); }, 0);
    return () => window.clearTimeout(timeout);
  }, [load]);

  async function saveExpense(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setBusy(true);
    setError("");
    setNotice("");
    try {
      await adminRequest("/admin/financial-analytics/expenses", {
        method: "POST",
        body: JSON.stringify({ ...expenseDraft, amount: Number(expenseDraft.amount) }),
      });
      setExpenseDraft({ ...expenseDraft, description: "", amount: "", documentReference: "" });
      setNotice("Expense recorded and submitted for approval.");
      await load();
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "Expense could not be recorded.");
    } finally {
      setBusy(false);
    }
  }

  async function expenseDecision(expense: ExpenseRow, target: "APPROVED" | "REJECTED") {
    const reason = window.prompt(`Reason for ${target.toLowerCase()} expense ${expense.id.slice(0, 8)}?`);
    if (!reason?.trim()) return;
    setBusy(true);
    try {
      await adminRequest(`/admin/financial-analytics/expenses/${expense.id}/status`, {
        method: "PATCH",
        body: JSON.stringify({ status: target, reason: reason.trim() }),
      });
      setNotice(`Expense ${target.toLowerCase()}.`);
      await load();
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "Expense decision failed.");
    } finally {
      setBusy(false);
    }
  }

  async function followUp(invoice: OutstandingRow, value: string) {
    try {
      await adminRequest(`/admin/financial-analytics/outstanding/${invoice.invoiceId}/follow-up`, {
        method: "PATCH",
        body: JSON.stringify({ followUpStatus: value, notes: invoice.notes }),
      });
      setNotice("Receivable follow-up updated.");
      await load();
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "Follow-up could not be updated.");
    }
  }

  async function downloadReport() {
    const params = new URLSearchParams({ format: reportFormat });
    if (range.from) params.set("from", range.from);
    if (range.to) params.set("to", range.to);
    try {
      await adminDownload(
        `/admin/financial-analytics/reports/${reportType}?${params.toString()}`,
        `auralife-${reportType.toLowerCase().replaceAll("_", "-")}.${reportFormat === "EXCEL" ? "xlsx" : reportFormat.toLowerCase()}`
      );
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "Report download failed.");
    }
  }

  function drillPeriod(periodValue: string) {
    const date = new Date(`${periodValue}T00:00:00Z`);
    let end = date;
    if (trendType === "weekly") {
      end = new Date(date);
      end.setUTCDate(date.getUTCDate() + 6);
    } else if (trendType === "monthly") {
      end = new Date(Date.UTC(date.getUTCFullYear(), date.getUTCMonth() + 1, 0));
    } else if (trendType === "yearly") {
      end = new Date(Date.UTC(date.getUTCFullYear(), 11, 31));
    }
    setPeriod("custom");
    setFrom(periodValue);
    setTo(end.toISOString().slice(0, 10));
  }

  const summary = dashboard?.summary;
  const trendData = dashboard?.trends?.[trendType] ?? [];

  return (
    <div className="financial-workspace">
      <div className="financial-toolbar">
        <div className="financial-periods" aria-label="Financial period">
          {(["today", "week", "month", "quarter", "year", "custom"] as const).map((value) => (
            <button key={value} className={period === value ? "active" : ""} onClick={() => setPeriod(value)}>
              {value === "today" ? "Today" : value === "week" ? "This Week" : value === "month" ? "This Month" :
                value === "quarter" ? "This Quarter" : value === "year" ? "This Year" : "Custom"}
            </button>
          ))}
        </div>
        {period === "custom" && (
          <div className="financial-date-range">
            <label>From<input type="date" value={from} onChange={(event) => setFrom(event.target.value)}/></label>
            <label>To<input type="date" value={to} onChange={(event) => setTo(event.target.value)}/></label>
          </div>
        )}
        <button className="admin-button secondary" onClick={() => void load()}><SlidersHorizontal size={14}/> Refresh</button>
      </div>
      {error && <p className="admin-error" role="alert">{error}</p>}
      {notice && <p className="wellness-note" role="status">{notice}</p>}

      <div className="financial-tabs">
        {TABS.map((value) => <button key={value} className={tab === value ? "active" : ""} onClick={() => setTab(value)}>{value}</button>)}
      </div>

      {tab === "Overview" && (
        <>
          <div className="financial-metrics">
            <MetricCard label="Total Revenue" value={rupees(summary?.totalRevenue)} detail="Net successful payments"/>
            <MetricCard label="Amount Collected" value={rupees(summary?.totalCollected)} detail="Actual cash collected minus refunds"/>
            <MetricCard label="Outstanding" value={rupees(summary?.outstandingPayments)} detail={`${summary?.overdueCount ?? 0} overdue invoices`} warning={(summary?.outstandingPayments ?? 0) > 0}/>
            <MetricCard label="Partially Paid" value={rupees(summary?.partiallyPaidAmount)} detail={`${summary?.pendingInvoiceCount ?? 0} pending invoices`}/>
            <MetricCard label="Pending Payments" value={rupees(summary?.pendingPayments)} detail="Awaiting verification"/>
            <MetricCard label="Total Refunds" value={rupees(summary?.totalRefunds)} detail="Completed refunds"/>
            <MetricCard label="Total Expenses" value={rupees(summary?.totalExpenses)} detail="Approved expenses"/>
            <MetricCard label="Net Profit" value={rupees(summary?.netProfit)} detail={`Revenue growth ${summary?.growthPercent == null ? "—" : `${summary.growthPercent.toFixed(2)}%`}`}/>
          </div>
          <div className="financial-overview-grid">
            <div className="financial-chart-card">
              <div className="financial-chart-head"><div><span>FINANCIAL VIEW</span><h3>Revenue & cash performance</h3></div><Activity size={18}/></div>
              <div className="financial-trend-switch">
                {["daily", "weekly", "monthly", "yearly"].map((value) => <button key={value} className={trendType === value ? "active" : ""} onClick={() => setTrendType(value)}>{value}</button>)}
              </div>
              <TrendChart data={trendData} title={`${trendType} net revenue`} onDrill={drillPeriod}/>
            </div>
            <div className="financial-chart-card">
              <div className="financial-chart-head"><div><span>CASH VS ACCRUAL</span><h3>Accounting view</h3></div><IndianRupee size={18}/></div>
              <dl className="financial-accounting-list">
                <div><dt>Cash collected</dt><dd>{rupees(summary?.totalCollected)}</dd></div>
                <div><dt>Cash outflows</dt><dd>{rupees(summary?.cashOutflows)}</dd></div>
                <div><dt>Net cash flow</dt><dd>{rupees(summary?.netCashFlow)}</dd></div>
                <div><dt>Accrual revenue</dt><dd>{rupees(summary?.accrualRevenue)}</dd></div>
                <div><dt>Accrual expenses</dt><dd>{rupees(summary?.accrualExpenses)}</dd></div>
                <div><dt>Accrual profit</dt><dd>{rupees(summary?.accrualProfit)}</dd></div>
              </dl>
            </div>
          </div>
          <div className="financial-overview-grid">
            <BarBreakdown title="Revenue by healing package" items={dashboard?.revenueByPackage ?? []} labelKey="packageName" onDrill={setSearch}/>
            <BarBreakdown title="Revenue by service type" items={dashboard?.revenueByServiceType ?? []} labelKey="serviceType" onDrill={setSearch}/>
          </div>
          <div className="financial-overview-grid">
            <BarBreakdown title="Monthly collection" items={dashboard?.trends?.monthly ?? []} labelKey="period" valueKey="netRevenue" onDrill={drillPeriod}/>
            <TrendChart data={dashboard?.trends?.monthly ?? []} title="Monthly profitability" metric="profit" onDrill={drillPeriod}/>
          </div>
          <div className="financial-overview-grid">
            <BarBreakdown title="New vs existing customers" items={dashboard?.revenueByCustomerType ?? []} labelKey="customerType" onDrill={setSearch}/>
            <BarBreakdown title="Expense breakdown" items={dashboard?.expenses.categories ?? []} labelKey="category" valueKey="amount" onDrill={() => setTab("Expenses")}/>
          </div>
          <div className="financial-overview-grid">
            <section className="financial-chart-card">
              <div className="financial-chart-head"><div><span>PAYMENT STATUS</span><h3>Transaction distribution</h3></div><Activity size={18}/></div>
              <div className="financial-status-list">
                {(dashboard?.paymentStatus ?? []).map((item) => (
                  <div key={item.status}><span><i className={`status-dot ${statusTone(item.status)}`}/>{item.status.replaceAll("_", " ")}</span><strong>{item.count} · {rupees(item.amount)}</strong></div>
                ))}
                {!dashboard?.paymentStatus.length && <p className="financial-empty">No persisted payment records.</p>}
              </div>
            </section>
          </div>
        </>
      )}

      {tab === "Transactions" && (
        <section className="financial-panel">
          <div className="financial-panel-head">
            <div><span>PAYMENT LEDGER</span><h2>All financial transactions</h2></div>
            <div className="financial-filters">
              <label><Search size={14}/><input value={search} onChange={(event) => setSearch(event.target.value)} placeholder="Customer, invoice, reference or package"/></label>
              <select value={status} onChange={(event) => setStatus(event.target.value)}><option value="">All statuses</option>{["PENDING","PAID","FAILED","REFUNDED","CANCELLED","OVERDUE"].map((value) => <option key={value}>{value}</option>)}</select>
              <select value={method} onChange={(event) => setMethod(event.target.value)}><option value="">All methods</option>{["CASH","UPI","BANK_TRANSFER","CARD","PAYMENT_GATEWAY","MANUAL","OTHER"].map((value) => <option key={value}>{value}</option>)}</select>
            </div>
          </div>
          <div className="admin-table-wrap"><table className="admin-table"><thead><tr><th>DATE</th><th>CUSTOMER</th><th>INVOICE / BOOKING</th><th>PACKAGE</th><th>METHOD</th><th>AMOUNT</th><th>STATUS</th><th>REFERENCE</th></tr></thead>
            <tbody>{transactions.map((item) => <tr key={item.transactionId}>
              <td>{item.paymentDate ? new Date(item.paymentDate).toLocaleString("en-IN", { timeZone: "Asia/Kolkata" }) : "—"}</td>
              <td>{item.customerName}<small>{item.customerId}</small></td>
              <td>{item.invoiceNumber || item.bookingReference || "—"}<small>{item.invoiceId || item.bookingId || "—"}</small></td>
              <td>{item.packageName || "—"}</td><td>{item.paymentMethod}</td><td>{rupees(item.amount)}</td>
              <td><span className={`admin-pill ${statusTone(item.status)}`}>{item.status}</span></td>
              <td className="mono">{item.transactionReference || item.reference}</td>
            </tr>)}</tbody></table></div>
          {!transactions.length && <p className="financial-empty">No transactions match the selected filters.</p>}
        </section>
      )}

      {tab === "Outstanding" && (
        <section className="financial-panel">
          <div className="financial-panel-head"><div><span>RECEIVABLES</span><h2>Outstanding & overdue balances</h2></div>
            <div className="financial-filters">
              <input value={outstandingCustomer} onChange={(event) => setOutstandingCustomer(event.target.value)} placeholder="Customer UUID"/>
              <input value={outstandingPackage} onChange={(event) => setOutstandingPackage(event.target.value)} placeholder="Package UUID"/>
              <select value={outstandingStatus} onChange={(event) => setOutstandingStatus(event.target.value)}><option value="">All invoice statuses</option>{["UNPAID","PARTIALLY_PAID","OVERDUE","PAID","CANCELLED"].map((value) => <option key={value}>{value}</option>)}</select>
            </div>
          </div>
          <div className="financial-customer-balances">
            {(outstanding?.customerBalances ?? []).map((item) => <div key={item.customerId}><span>{item.customerName}</span><strong>{rupees(item.outstanding)}</strong></div>)}
          </div>
          <div className="admin-table-wrap"><table className="admin-table"><thead><tr><th>CUSTOMER</th><th>INVOICE</th><th>TOTAL</th><th>PAID</th><th>OUTSTANDING</th><th>DUE</th><th>OVERDUE</th><th>FOLLOW-UP</th></tr></thead>
            <tbody>{(outstanding?.rows ?? []).map((item) => <tr key={item.invoiceId}>
              <td>{item.customerName}<small>{item.customerId}</small></td><td>{item.invoiceNumber}</td>
              <td>{rupees(item.totalAmount)}</td><td>{rupees(item.paidAmount)}</td><td>{rupees(item.outstandingAmount)}</td>
              <td>{item.dueDate || "On receipt"}<details><summary>Partial payment history</summary>{item.partialPaymentHistory.map((payment) => <small key={payment.paymentId}>{payment.status} · {rupees(payment.amount)} · {payment.transactionReference || payment.reference}</small>)}</details></td>
              <td>{item.overdueDays} day(s)</td>
              <td><select value={item.followUpStatus} onChange={(event) => void followUp(item, event.target.value)}>
                {["NOT_CONTACTED","CONTACTED","PROMISE_TO_PAY","DISPUTED","RESOLVED"].map((value) => <option key={value}>{value}</option>)}
              </select></td>
            </tr>)}</tbody></table></div>
          {!outstanding?.rows.length && <p className="financial-empty">No outstanding invoices for this range.</p>}
        </section>
      )}

      {tab === "Packages" && (
        <section className="financial-panel">
          <div className="financial-panel-head"><div><span>ACTIVE PACKAGES</span><h2>Package financial tracking</h2></div></div>
          <div className="admin-table-wrap"><table className="admin-table"><thead><tr><th>CUSTOMER / PACKAGE</th><th>SESSION TYPE</th><th>PURCHASE</th><th>COLLECTED</th><th>OUTSTANDING</th><th>SESSIONS</th><th>EXPIRY</th><th>RENEWAL</th></tr></thead>
            <tbody>{packages.map((item) => <tr key={item.packageId}>
              <td>{item.customerName}<small>{item.packageName}</small></td><td>{item.sessionType}</td>
              <td>{rupees(item.purchaseAmount)}</td><td>{rupees(item.amountCollected)}</td><td>{rupees(item.outstandingBalance)}</td>
              <td>{item.sessionsCompleted}/{item.sessionsIncluded}<small>{item.remainingSessions} remaining</small></td>
              <td>{item.expiryDate || "No expiry"}</td><td>{rupees(item.renewalAmount)}</td>
            </tr>)}</tbody></table></div>
          {!packages.length && <p className="financial-empty">No active package records.</p>}
        </section>
      )}

      {tab === "Refunds" && (
        <section className="financial-panel">
          <div className="financial-panel-head"><div><span>REFUND CONTROL</span><h2>Refund requests & approvals</h2></div></div>
          <div className="financial-metrics">
            <MetricCard label="Requests" value={String(dashboard?.refunds.requests ?? 0)} detail="All refund requests"/>
            <MetricCard label="Pending" value={String(dashboard?.refunds.pending ?? 0)} detail="Awaiting approval"/>
            <MetricCard label="Approved" value={String(dashboard?.refunds.approved ?? 0)} detail="Processing"/>
            <MetricCard label="Completed" value={rupees(dashboard?.refunds.totalRefunds)} detail={`${dashboard?.refunds.completed ?? 0} completed refunds`}/>
          </div>
          <div className="admin-table-wrap"><table className="admin-table"><thead><tr><th>CUSTOMER</th><th>PAYMENT</th><th>AMOUNT</th><th>REASON</th><th>STATUS</th><th>REFERENCE</th></tr></thead>
            <tbody>{(refunds?.items ?? []).map((item) => <tr key={item.id}>
              <td>{item.customerName}<small>{item.invoiceNumber || "No invoice"}</small></td><td className="mono">{item.paymentReference}</td>
              <td>{rupees(item.amount)}</td><td>{item.reason}<details><summary>Approval history</summary>{item.history.map((history, index) => <small key={`${history.createdAt}-${index}`}>{history.action} · {history.result}</small>)}</details></td><td><span className={`admin-pill ${statusTone(item.status)}`}>{item.status}</span></td>
              <td className="mono">{item.refundReference || "—"}</td>
            </tr>)}</tbody></table></div>
        </section>
      )}

      {tab === "Expenses" && (
        <div className="financial-expense-layout">
          <section className="financial-panel">
            <div className="financial-panel-head"><div><span>EXPENSE MANAGEMENT</span><h2>Record business expense</h2></div></div>
            <form className="financial-expense-form" onSubmit={saveExpense}>
              <label>Category<select value={expenseDraft.category} onChange={(event) => setExpenseDraft({ ...expenseDraft, category: event.target.value })}>{["OPERATING","SOFTWARE_SUBSCRIPTION","MARKETING","COMMUNICATION","HEALER_PAYOUT","OTHER"].map((value) => <option key={value}>{value}</option>)}</select></label>
              <label>Description<textarea required maxLength={1000} value={expenseDraft.description} onChange={(event) => setExpenseDraft({ ...expenseDraft, description: event.target.value })}/></label>
              <div><label>Amount<input required type="number" min="0.01" step="0.01" value={expenseDraft.amount} onChange={(event) => setExpenseDraft({ ...expenseDraft, amount: event.target.value })}/></label><label>Expense date<input required type="date" value={expenseDraft.expenseDate} onChange={(event) => setExpenseDraft({ ...expenseDraft, expenseDate: event.target.value })}/></label></div>
              <div><label>Payment method<select value={expenseDraft.paymentMethod} onChange={(event) => setExpenseDraft({ ...expenseDraft, paymentMethod: event.target.value })}>{["CASH","UPI","BANK_TRANSFER","CARD","PAYMENT_GATEWAY","MANUAL","OTHER"].map((value) => <option key={value}>{value}</option>)}</select></label><label>Payment status<select value={expenseDraft.paymentStatus} onChange={(event) => setExpenseDraft({ ...expenseDraft, paymentStatus: event.target.value })}>{["PENDING","PAID","CANCELLED"].map((value) => <option key={value}>{value}</option>)}</select></label></div>
              <label>Supporting document reference<input value={expenseDraft.documentReference} onChange={(event) => setExpenseDraft({ ...expenseDraft, documentReference: event.target.value })} placeholder="Storage path, URL or reference"/></label>
              <button className="admin-button primary" disabled={busy}>Submit expense</button>
            </form>
          </section>
          <section className="financial-panel">
            <div className="financial-panel-head"><div><span>EXPENSE APPROVALS</span><h2>Recorded expenses</h2></div></div>
            <div className="admin-table-wrap"><table className="admin-table"><thead><tr><th>DATE</th><th>CATEGORY</th><th>DESCRIPTION</th><th>AMOUNT</th><th>METHOD / PAYMENT</th><th>APPROVAL</th><th>ACTION</th></tr></thead>
              <tbody>{expenses.map((item) => <tr key={item.id}>
                <td>{item.expenseDate}</td><td>{item.category}</td><td>{item.description}<small>{item.documentReference || "No document reference"}</small><details><summary>Approval history</summary>{item.approvalHistory.map((history, index) => <small key={`${history.createdAt}-${index}`}>{history.toStatus} · {history.actorEmail} · {history.reason}</small>)}</details></td>
                <td>{rupees(item.amount)}</td><td>{item.paymentMethod}<small>{item.paymentStatus}</small></td>
                <td><span className={`admin-pill ${statusTone(item.approvalStatus)}`}>{item.approvalStatus}</span></td>
                <td>{item.approvalStatus === "PENDING_APPROVAL" && <div className="financial-row-actions"><button className="admin-button tiny primary" disabled={busy} onClick={() => void expenseDecision(item, "APPROVED")}>Approve</button><button className="admin-button tiny danger" disabled={busy} onClick={() => void expenseDecision(item, "REJECTED")}>Reject</button></div>}</td>
              </tr>)}</tbody></table></div>
          </section>
        </div>
      )}

      {tab === "Payouts" && (
        <section className="financial-panel">
          <div className="financial-panel-head"><div><span>HEALER FINANCIALS</span><h2>Organization-wide payout analytics</h2></div></div>
          <div className="financial-metrics">
            <MetricCard label="Applicable Payout" value={rupees(dashboard?.healerPayouts.applicablePayout)} detail="Configured payout amount"/>
            <MetricCard label="Pending Payout" value={rupees(dashboard?.healerPayouts.pendingPayout)} detail="Awaiting payment"/>
            <MetricCard label="Paid Payout" value={rupees(dashboard?.healerPayouts.paidPayout)} detail="Completed payout"/>
          </div>
          <div className="admin-table-wrap"><table className="admin-table"><thead><tr><th>HEALER</th><th>ASSIGNED</th><th>COMPLETED</th><th>PENDING PAYOUT</th><th>PAID PAYOUT</th></tr></thead>
            <tbody>{(dashboard?.healerPayouts.healers ?? []).map((item) => <tr key={item.healerId}><td>{item.healerName}</td><td>{item.assignedSessions}</td><td>{item.completedSessions}</td><td>{rupees(item.pendingPayout)}</td><td>{rupees(item.paidPayout)}</td></tr>)}</tbody></table></div>
        </section>
      )}

      {tab === "Reports" && (
        <section className="financial-panel">
          <div className="financial-panel-head"><div><span>FINANCIAL REPORTS</span><h2>Professional downloadable reports</h2></div></div>
          <div className="financial-report-form">
            <label>Report<select value={reportType} onChange={(event) => setReportType(event.target.value as typeof reportType)}>{REPORT_TYPES.map((value) => <option key={value} value={value}>{value.replaceAll("_", " ")}</option>)}</select></label>
            <label>Format<select value={reportFormat} onChange={(event) => setReportFormat(event.target.value)}>{["CSV","EXCEL","PDF"].map((value) => <option key={value}>{value}</option>)}</select></label>
            <button className="admin-button primary" onClick={() => void downloadReport()}><Download size={14}/> Download report</button>
          </div>
          <p className="admin-muted">Reports use the selected date range and actual persisted payment, invoice, refund, expense, package, and payout records. All timestamps are in Asia/Kolkata.</p>
        </section>
      )}
    </div>
  );
}
