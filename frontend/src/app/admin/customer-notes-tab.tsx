"use client";

import { useCallback, useEffect, useMemo, useState, type FormEvent } from "react";
import { Archive, Clock3, FileText, Plus, Search, ShieldCheck, Users, X } from "lucide-react";
import type { CustomerProfileDetail } from "../../lib/api";
import { formatDateTimeInIndia } from "../../lib/time";
import { adminRequest } from "../../lib/api";
import "./customer-notes.css";

type NoteCategory = { id: string; name: string; active: boolean };
type CustomerNote = {
  id: string;
  title: string;
  scope: "CUSTOMER" | "CASE" | "SESSION";
  categoryId: string;
  category: string;
  content: string;
  caseEpisodeId: string | null;
  caseRef: string | null;
  therapySessionId: string | null;
  relatedBookingId: string | null;
  bookingReference: string | null;
  createdById: string | null;
  createdBy: string;
  createdAt: string;
  updatedAt: string;
  modifiedByName: string;
  revision: number;
  visibility: "INTERNAL" | "SHARED";
  priority: "NORMAL" | "IMPORTANT" | "URGENT";
  archivedAt: string | null;
};
type NoteHistory = {
  id: string;
  revision: number;
  action: string;
  actor: string;
  snapshot: string;
  recordedAt: string;
};
type NotesResponse = {
  notes: CustomerNote[];
  summary: {
    total: number;
    customerNotes: number;
    caseNotes: number;
    sessionNotes: number;
    internalNotes: number;
    sharedNotes: number;
  };
};
type NoteDraft = {
  title: string;
  scope: CustomerNote["scope"];
  categoryId: string;
  content: string;
  caseEpisodeId: string;
  therapySessionId: string;
  relatedBookingId: string;
  visibility: CustomerNote["visibility"];
  priority: CustomerNote["priority"];
};

const EMPTY_SUMMARY: NotesResponse["summary"] = {
  total: 0,
  customerNotes: 0,
  caseNotes: 0,
  sessionNotes: 0,
  internalNotes: 0,
  sharedNotes: 0,
};

function field(row: Record<string, unknown>, key: string, fallback = ""): string {
  const value = row[key];
  return typeof value === "string" || typeof value === "number" ? String(value) : fallback;
}

function noteDate(value: string | null | undefined): string {
  if (!value) return "—";
  try {
    return formatDateTimeInIndia(value);
  } catch {
    return "—";
  }
}

export function CustomerNotesTab({ detail }: { detail: CustomerProfileDetail }) {
  const [records, setRecords] = useState<CustomerNote[]>([]);
  const [summary, setSummary] = useState(EMPTY_SUMMARY);
  const [categories, setCategories] = useState<NoteCategory[]>([]);
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [search, setSearch] = useState("");
  const [scope, setScope] = useState("");
  const [categoryId, setCategoryId] = useState("");
  const [caseFilter, setCaseFilter] = useState("");
  const [sessionFilter, setSessionFilter] = useState("");
  const [creatorFilter, setCreatorFilter] = useState("");
  const [from, setFrom] = useState("");
  const [to, setTo] = useState("");
  const [visibility, setVisibility] = useState("");
  const [includeArchived, setIncludeArchived] = useState(false);
  const [dialogOpen, setDialogOpen] = useState(false);
  const [editing, setEditing] = useState<CustomerNote | null>(null);
  const [draft, setDraft] = useState<NoteDraft>({
    title: "",
    scope: "CUSTOMER",
    categoryId: "",
    content: "",
    caseEpisodeId: "",
    therapySessionId: "",
    relatedBookingId: "",
    visibility: "INTERNAL",
    priority: "NORMAL",
  });
  const [historyFor, setHistoryFor] = useState("");
  const [history, setHistory] = useState<NoteHistory[]>([]);
  const [newCategory, setNewCategory] = useState("");

  const sessionRows = detail.sessions as Array<Record<string, unknown>>;
  const bookingRows = detail.bookings as Array<Record<string, unknown>>;
  const caseRows = detail.cases;

  const filters = useMemo(() => {
    const query = new URLSearchParams();
    if (search.trim()) query.set("search", search.trim());
    if (scope) query.set("scope", scope);
    if (categoryId) query.set("categoryId", categoryId);
    if (caseFilter) query.set("caseId", caseFilter);
    if (sessionFilter) query.set("sessionId", sessionFilter);
    if (creatorFilter) query.set("creatorId", creatorFilter);
    if (from) query.set("from", from);
    if (to) query.set("to", to);
    if (visibility) query.set("visibility", visibility);
    if (includeArchived) query.set("includeArchived", "true");
    return query.toString();
  }, [caseFilter, categoryId, creatorFilter, from, includeArchived, scope, search, sessionFilter, to, visibility]);

  const load = useCallback(async () => {
    setError("");
    try {
      const [result, loadedCategories] = await Promise.all([
        adminRequest<NotesResponse>(
          `/admin/customers/${detail.profile.id}/notes${filters ? `?${filters}` : ""}`,
        ),
        adminRequest<NoteCategory[]>("/admin/note-categories?includeInactive=true"),
      ]);
      setRecords(result.notes);
      setSummary(result.summary);
      setCategories(loadedCategories);
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "Customer notes could not be loaded.");
    } finally {
      setLoading(false);
    }
  }, [detail.profile.id, filters]);

  useEffect(() => {
    const timer = window.setTimeout(() => void load(), search ? 220 : 0);
    return () => window.clearTimeout(timer);
  }, [load, search]);

  const activeCategories = categories.filter((item) => item.active);
  const creatorOptions = Array.from(
    new Map(records.filter((item) => item.createdById).map((item) => [item.createdById, item.createdBy])).entries(),
  );

  function openCreate() {
    setEditing(null);
    setDraft({
      title: "",
      scope: "CUSTOMER",
      categoryId: activeCategories.find((item) => item.name === "General Information")?.id
        ?? activeCategories[0]?.id ?? "",
      content: "",
      caseEpisodeId: "",
      therapySessionId: "",
      relatedBookingId: "",
      visibility: "INTERNAL",
      priority: "NORMAL",
    });
    setDialogOpen(true);
  }

  function openEdit(note: CustomerNote) {
    setEditing(note);
    setDraft({
      title: note.title,
      scope: note.scope,
      categoryId: note.categoryId,
      content: note.content,
      caseEpisodeId: note.caseEpisodeId ?? "",
      therapySessionId: note.therapySessionId ?? "",
      relatedBookingId: note.relatedBookingId ?? "",
      visibility: note.visibility,
      priority: note.priority,
    });
    setDialogOpen(true);
  }

  async function saveNote(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setBusy(true);
    setError("");
    const selectedSession = sessionRows.find((item) => field(item, "id") === draft.therapySessionId);
    const caseEpisodeId = draft.scope === "SESSION"
      ? field(selectedSession ?? {}, "caseEpisodeId", draft.caseEpisodeId)
      : draft.scope === "CASE" ? draft.caseEpisodeId : "";
    const payload = {
      title: draft.title.trim(),
      scope: draft.scope,
      categoryId: draft.categoryId,
      content: draft.content.trim(),
      caseEpisodeId: caseEpisodeId || null,
      therapySessionId: draft.scope === "SESSION" ? draft.therapySessionId : null,
      relatedBookingId: draft.relatedBookingId || null,
      visibility: draft.visibility,
      priority: draft.priority,
    };
    try {
      await adminRequest(
        editing
          ? `/admin/customers/${detail.profile.id}/notes/${editing.id}`
          : `/admin/customers/${detail.profile.id}/notes`,
        { method: editing ? "PUT" : "POST", body: JSON.stringify(payload) },
      );
      setDialogOpen(false);
      setEditing(null);
      await load();
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "The note could not be saved.");
    } finally {
      setBusy(false);
    }
  }

  async function archiveNote(note: CustomerNote) {
    if (!window.confirm(`Archive “${note.title}”? It will remain available in note history.`)) return;
    setBusy(true);
    setError("");
    try {
      await adminRequest(
        `/admin/customers/${detail.profile.id}/notes/${note.id}/archive`,
        { method: "POST" },
      );
      await load();
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "The note could not be archived.");
    } finally {
      setBusy(false);
    }
  }

  async function showHistory(note: CustomerNote) {
    setHistoryFor(note.id);
    setHistory([]);
    try {
      setHistory(await adminRequest<NoteHistory[]>(
        `/admin/customers/${detail.profile.id}/notes/${note.id}/history`,
      ));
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "Note history could not be loaded.");
      setHistoryFor("");
    }
  }

  async function addCategory(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!newCategory.trim()) return;
    setBusy(true);
    setError("");
    try {
      await adminRequest("/admin/note-categories", {
        method: "POST",
        body: JSON.stringify({ name: newCategory.trim(), active: true }),
      });
      setNewCategory("");
      await load();
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "The category could not be added.");
    } finally {
      setBusy(false);
    }
  }

  async function toggleCategory(category: NoteCategory) {
    setBusy(true);
    setError("");
    try {
      await adminRequest(`/admin/note-categories/${category.id}`, {
        method: "PATCH",
        body: JSON.stringify({ name: category.name, active: !category.active }),
      });
      await load();
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "The category could not be updated.");
    } finally {
      setBusy(false);
    }
  }

  const casesById = new Map(caseRows.map((item) => [item.id, item]));
  const selectedSession = sessionRows.find((item) => field(item, "id") === draft.therapySessionId);
  const selectedCategory = activeCategories.find((item) => item.id === draft.categoryId);
  const categoryMustStayInternal = selectedCategory?.name === "Healer Observation"
    || selectedCategory?.name === "Administrative Notes";
  const summaryCards = [
    { label: "Total notes", count: summary.total, Icon: FileText, tone: "green" },
    { label: "Customer notes", count: summary.customerNotes, Icon: Users, tone: "blue" },
    { label: "Case notes", count: summary.caseNotes, Icon: FileText, tone: "violet" },
    { label: "Session notes", count: summary.sessionNotes, Icon: Clock3, tone: "amber" },
    { label: "Internal", count: summary.internalNotes, Icon: ShieldCheck, tone: "slate" },
    { label: "Shared", count: summary.sharedNotes, Icon: Users, tone: "teal" },
  ];

  return <section className="customer-notes">
    <div className="customer-notes-heading">
      <div>
        <span className="admin-eyebrow">CUSTOMER PROFILE · NOTES</span>
        <h3>Notes & observations</h3>
        <p>One secure timeline for customer, case and session notes across healing journeys.</p>
      </div>
      <button type="button" className="admin-button primary" onClick={openCreate}>
        <Plus size={14}/> Add note
      </button>
    </div>

    {error && <p className="admin-error" role="alert">{error}</p>}

    <div className="customer-note-summary" aria-label="Note summary">
      {summaryCards.map(({ label, count, Icon, tone }) => <article
        className={`customer-note-metric ${tone}`} key={label}>
        <span><Icon size={15}/>{label}</span><strong>{count}</strong>
      </article>)}
    </div>

    <div className="customer-note-toolbar">
      <label className="customer-note-search"><Search size={14}/><input value={search}
        onChange={(event) => setSearch(event.target.value)} placeholder="Search title or note content"/></label>
      <select aria-label="Filter by note level" value={scope} onChange={(event) => setScope(event.target.value)}>
        <option value="">All note levels</option><option value="CUSTOMER">Customer-level</option>
        <option value="CASE">Case-level</option><option value="SESSION">Session-level</option>
      </select>
      <select aria-label="Filter by category" value={categoryId} onChange={(event) => setCategoryId(event.target.value)}>
        <option value="">All categories</option>{categories.map((item) =>
          <option value={item.id} key={item.id}>{item.name}{item.active ? "" : " (inactive)"}</option>)}
      </select>
      <select aria-label="Filter by case" value={caseFilter} onChange={(event) => setCaseFilter(event.target.value)}>
        <option value="">All cases</option>{caseRows.map((item) =>
          <option value={item.id} key={item.id}>{item.caseRef}</option>)}
      </select>
      <select aria-label="Filter by session" value={sessionFilter} onChange={(event) => setSessionFilter(event.target.value)}>
        <option value="">All sessions</option>{sessionRows.map((item) =>
          <option value={field(item, "id")} key={field(item, "id")}>
            {field(item, "caseRef", "Session")} · {field(item, "sessionNumber", field(item, "id").slice(0, 8))}
          </option>)}
      </select>
      <select aria-label="Filter by creator" value={creatorFilter} onChange={(event) => setCreatorFilter(event.target.value)}>
        <option value="">All creators</option>{creatorOptions.map(([id, name]) =>
          <option value={id ?? ""} key={id}>{name}</option>)}
      </select>
      <label>From<input type="date" value={from} onChange={(event) => setFrom(event.target.value)}/></label>
      <label>To<input type="date" value={to} onChange={(event) => setTo(event.target.value)}/></label>
      <select aria-label="Filter by visibility" value={visibility} onChange={(event) => setVisibility(event.target.value)}>
        <option value="">All visibility</option><option value="INTERNAL">Internal</option>
        <option value="SHARED">Shared</option>
      </select>
      <label className="customer-note-archived-filter"><input type="checkbox" checked={includeArchived}
        onChange={(event) => setIncludeArchived(event.target.checked)}/> Include archived</label>
    </div>

    {loading ? <p className="admin-muted">Loading customer notes...</p>
      : records.length ? <div className="customer-note-timeline">
        {records.map((note) => <article className={`customer-note-card ${note.archivedAt ? "archived" : ""}`} key={note.id}>
          <div className="customer-note-card-top">
            <div className="customer-note-title">
              <span className={`customer-note-visibility ${note.visibility.toLowerCase()}`}>
                {note.visibility === "SHARED" ? "Shared with customer" : "Internal"}
              </span>
              <h4>{note.title}</h4>
            </div>
            <span className={`customer-note-priority ${note.priority.toLowerCase()}`}>{note.priority}</span>
          </div>
          <div className="customer-note-metadata">
            <span>{note.category}</span><span>{note.scope.toLowerCase()} level</span>
            {note.caseEpisodeId && <span>Case {note.caseRef || "Case"} · {note.caseEpisodeId}</span>}
            {note.therapySessionId && <span>Session {note.therapySessionId}</span>}
            {note.bookingReference && <span>Booking {note.bookingReference}</span>}
            <span>By {note.createdBy}</span><span>{noteDate(note.createdAt)}</span>
            {note.revision > 1 && <span>Modified by {note.modifiedByName} · {noteDate(note.updatedAt)}</span>}
            {note.archivedAt && <span>Archived {noteDate(note.archivedAt)}</span>}
          </div>
          <p className="customer-note-content">{note.content}</p>
          <div className="customer-note-actions">
            <small>Note ID {note.id} · Revision {note.revision}</small>
            <button type="button" className="admin-button tiny secondary" onClick={() => void showHistory(note)}>
              <Clock3 size={12}/> History
            </button>
            {!note.archivedAt && <>
              <button type="button" className="admin-button tiny secondary" onClick={() => openEdit(note)}>Edit</button>
              <button type="button" className="admin-button tiny secondary" disabled={busy}
                onClick={() => void archiveNote(note)}><Archive size={12}/> Archive</button>
            </>}
          </div>
          {historyFor === note.id && <div className="customer-note-history">
            <div className="customer-note-history-head"><strong>Complete note history</strong>
              <button type="button" onClick={() => setHistoryFor("")} aria-label="Close note history"><X size={14}/></button>
            </div>
            {history.map((item) => {
              let snapshot: Record<string, unknown> = {};
              try { snapshot = JSON.parse(item.snapshot) as Record<string, unknown>; } catch { snapshot = {}; }
              return <div className="customer-note-history-item" key={item.id}>
                <strong>Revision {item.revision} · {item.action}</strong>
                <small>{item.actor} · {noteDate(item.recordedAt)}</small>
                <p>{field(snapshot, "title")} · {field(snapshot, "visibility")} · {field(snapshot, "priority")}</p>
                <p>{field(snapshot, "content")}</p>
              </div>;
            })}
          </div>}
        </article>)}
      </div> : <div className="customer-note-empty"><FileText size={23}/><strong>No notes match these filters</strong>
        <span>Create a customer, case or session note to begin the timeline.</span></div>}

    <section className="customer-note-category-manager">
      <div><h4>Note categories</h4><p>Manage the available categories used across customer records.</p></div>
      <form onSubmit={(event) => void addCategory(event)}>
        <input aria-label="New note category" maxLength={80} value={newCategory}
          onChange={(event) => setNewCategory(event.target.value)} placeholder="Add a category"/>
        <button type="submit" className="admin-button secondary" disabled={busy || !newCategory.trim()}>Add category</button>
      </form>
      <div className="customer-note-category-list">{categories.map((item) =>
        <span className={item.active ? "" : "inactive"} key={item.id}>{item.name}
          <button type="button" disabled={busy} onClick={() => void toggleCategory(item)}>
            {item.active ? "Deactivate" : "Activate"}
          </button>
        </span>)}
      </div>
    </section>

    {dialogOpen && <div className="customer-note-dialog-backdrop" role="presentation">
      <form className="customer-note-dialog" onSubmit={(event) => void saveNote(event)}>
        <header><div><span className="admin-eyebrow">{editing ? "EDIT NOTE" : "NEW NOTE"}</span>
          <h3>{editing ? "Update note" : "Add a customer note"}</h3></div>
          <button type="button" onClick={() => setDialogOpen(false)} aria-label="Close"><X size={17}/></button>
        </header>
        <label>Note title<input required maxLength={200} value={draft.title}
          onChange={(event) => setDraft({ ...draft, title: event.target.value })}/></label>
        <div className="admin-form-row">
          <label>Note level<select required disabled={Boolean(editing)} value={draft.scope}
            onChange={(event) => setDraft({ ...draft, scope: event.target.value as NoteDraft["scope"], caseEpisodeId: "", therapySessionId: "", relatedBookingId: "" })}>
            <option value="CUSTOMER">Customer-level</option><option value="CASE">Case-level</option>
            <option value="SESSION">Session-level</option>
          </select></label>
          <label>Category<select required value={draft.categoryId}
            onChange={(event) => {
              const nextCategory = activeCategories.find((item) => item.id === event.target.value);
              setDraft({
                ...draft,
                categoryId: event.target.value,
                visibility: nextCategory?.name === "Healer Observation"
                  || nextCategory?.name === "Administrative Notes" ? "INTERNAL" : draft.visibility,
              });
            }}>
            {activeCategories.map((item) => <option value={item.id} key={item.id}>{item.name}</option>)}
          </select></label>
        </div>
        {draft.scope === "CASE" && <label>Related case<select required disabled={Boolean(editing)}
          value={draft.caseEpisodeId} onChange={(event) => setDraft({ ...draft, caseEpisodeId: event.target.value })}>
          <option value="">Select a case</option>{caseRows.map((item) =>
            <option value={item.id} key={item.id}>{item.caseRef} · {item.title || "Healing case"}</option>)}
        </select></label>}
        {draft.scope === "SESSION" && <label>Related session<select required disabled={Boolean(editing)}
          value={draft.therapySessionId} onChange={(event) => setDraft({ ...draft, therapySessionId: event.target.value })}>
          <option value="">Select a session</option>{sessionRows.map((item) =>
            <option value={field(item, "id")} key={field(item, "id")}>
              {field(item, "caseRef", "Case")} · {field(item, "sessionNumber", field(item, "id").slice(0, 8))}
            </option>)}
        </select></label>}
        {draft.scope === "SESSION" && selectedSession && <p className="customer-note-linked-case">
          Automatically linked case: {field(selectedSession, "caseRef",
            casesById.get(field(selectedSession, "caseEpisodeId"))?.caseRef ?? "Case")}
        </p>}
        <label>Related booking reference (optional)<select disabled={Boolean(editing)} value={draft.relatedBookingId}
          onChange={(event) => setDraft({ ...draft, relatedBookingId: event.target.value })}>
          <option value="">No related booking</option>{bookingRows.map((item) =>
            <option value={field(item, "id")} key={field(item, "id")}>
              {field(item, "bookingReference", field(item, "id").slice(0, 8))}
            </option>)}
        </select></label>
        <label>Note description<textarea required maxLength={10000} rows={5} value={draft.content}
          onChange={(event) => setDraft({ ...draft, content: event.target.value })}/></label>
        <div className="admin-form-row">
          <label>Visibility<select value={draft.visibility}
            onChange={(event) => setDraft({ ...draft, visibility: event.target.value as NoteDraft["visibility"] })}>
            <option value="INTERNAL">Internal only</option><option value="SHARED" disabled={categoryMustStayInternal}>Shared with customer</option>
          </select></label>
          <label>Priority<select value={draft.priority}
            onChange={(event) => setDraft({ ...draft, priority: event.target.value as NoteDraft["priority"] })}>
            <option value="NORMAL">Normal</option><option value="IMPORTANT">Important</option>
            <option value="URGENT">Urgent</option>
          </select></label>
        </div>
        <p className="customer-note-private-hint"><ShieldCheck size={14}/> Internal notes are never shown in the customer portal.
          Only explicitly shared notes approved by an administrator appear there. Healer Observation and Administrative Notes always remain internal.</p>
        <footer><button type="button" className="admin-button secondary" onClick={() => setDialogOpen(false)}>Cancel</button>
          <button type="submit" className="admin-button primary" disabled={busy || !activeCategories.length}>
            {busy ? "Saving..." : editing ? "Save changes" : "Create note"}
          </button></footer>
      </form>
    </div>}
  </section>;
}
