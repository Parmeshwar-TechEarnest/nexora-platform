import { useEffect, useState } from "react";
import {
  createVtbBoard,
  fetchTables,
  fetchVtbBoards,
  fetchVtbCards,
  moveVtbCard,
  saveRecord,
} from "../api";
import type { TableSummary, VtbBoard, VtbBoardCards } from "../api";
import { useAuth } from "../auth";
import { AppShell } from "../components/AppShell";

export function VtbPage() {
  const { user } = useAuth();
  const isAdmin = user?.role === "ADMIN";
  const [boards, setBoards] = useState<VtbBoard[]>([]);
  const [selectedId, setSelectedId] = useState("");
  const [boardData, setBoardData] = useState<VtbBoardCards | null>(null);
  const [tables, setTables] = useState<TableSummary[]>([]);
  const [newName, setNewName] = useState("");
  const [newTableId, setNewTableId] = useState("");
  const [newLaneField, setNewLaneField] = useState("state");
  const [editingCardId, setEditingCardId] = useState<string | null>(null);
  const [editSummary, setEditSummary] = useState("");
  const [editComment, setEditComment] = useState("");
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  async function reload(keepId?: string) {
    const [loadedBoards, loadedTables] = await Promise.all([fetchVtbBoards(), fetchTables()]);
    setBoards(loadedBoards);
    setTables(loadedTables);
    if (!newTableId && loadedTables.length > 0) {
      setNewTableId(loadedTables[0].id);
    }
    const targetId = keepId || (selectedId && loadedBoards.some((b) => b.id === selectedId)
      ? selectedId
      : loadedBoards[0]?.id ?? "");
    setSelectedId(targetId);
  }

  useEffect(() => {
    reload().catch((caught: unknown) => setError(caught instanceof Error ? caught.message : "Unable to load boards"));
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  useEffect(() => {
    if (!selectedId) {
      setBoardData(null);
      return;
    }
    fetchVtbCards(selectedId)
      .then(setBoardData)
      .catch((caught: unknown) => setError(caught instanceof Error ? caught.message : "Unable to load cards"));
  }, [selectedId]);

  async function handleCreate() {
    if (!newName.trim() || !newTableId) {
      return;
    }
    setBusy(true);
    setError(null);
    try {
      const created = await createVtbBoard({
        name: newName.trim(),
        tableId: newTableId,
        laneField: newLaneField.trim() || "state",
      });
      setNewName("");
      await reload(created.id);
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Unable to create board");
    } finally {
      setBusy(false);
    }
  }

  async function handleMove(recordId: string, laneValue: string) {
    if (!selectedId || !laneValue) {
      return;
    }
    setBusy(true);
    setError(null);
    try {
      const updated = await moveVtbCard(selectedId, recordId, laneValue);
      setBoardData(updated);
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Unable to move card");
    } finally {
      setBusy(false);
    }
  }

  async function handleQuickSave(recordId: string) {
    if (!boardData || !selectedId) {
      return;
    }
    setBusy(true);
    setError(null);
    try {
      const values: Record<string, string> = {};
      if (editSummary.trim()) {
        values.short_description = editSummary.trim();
      }
      if (editComment.trim()) {
        values.work_notes = editComment.trim();
      }
      await saveRecord(boardData.board.tableId, values, recordId);
      setEditingCardId(null);
      setEditSummary("");
      setEditComment("");
      const updated = await fetchVtbCards(selectedId);
      setBoardData(updated);
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Unable to update card");
    } finally {
      setBusy(false);
    }
  }

  return (
    <AppShell>
      {error ? <div className="alert alert-danger">{error}</div> : null}
      <div className="d-flex flex-wrap justify-content-between align-items-center gap-2 mb-3">
        <div>
          <h1 className="h4 mb-0">Visual Task Boards</h1>
          <p className="text-secondary small mb-0">Kanban lanes over any table, grouped by state, priority, or assignee.</p>
        </div>
        {boards.length > 0 ? (
          <select
            className="form-select form-select-sm"
            style={{ width: "auto", minWidth: 220 }}
            value={selectedId}
            onChange={(e) => setSelectedId(e.target.value)}
          >
            {boards.map((b) => (
              <option key={b.id} value={b.id}>{b.name} ({b.laneField})</option>
            ))}
          </select>
        ) : null}
      </div>

      {isAdmin ? (
        <section className="panel mb-3">
          <h2 className="h6">New board</h2>
          <div className="row g-2 align-items-end">
            <div className="col-md-4">
              <label className="form-label" htmlFor="vtb-name">Board name</label>
              <input id="vtb-name" className="form-control form-control-sm" value={newName} onChange={(e) => setNewName(e.target.value)} placeholder="e.g. Incident Triage" />
            </div>
            <div className="col-md-4">
              <label className="form-label" htmlFor="vtb-table">Table</label>
              <select id="vtb-table" className="form-select form-select-sm" value={newTableId} onChange={(e) => setNewTableId(e.target.value)}>
                {tables.map((t) => (
                  <option key={t.id} value={t.id}>{t.label}</option>
                ))}
              </select>
            </div>
            <div className="col-md-2">
              <label className="form-label" htmlFor="vtb-lane">Lane field</label>
              <input id="vtb-lane" className="form-control form-control-sm" value={newLaneField} onChange={(e) => setNewLaneField(e.target.value)} />
            </div>
            <div className="col-md-2">
              <button type="button" className="btn btn-accent btn-sm w-100" disabled={busy || !newName.trim() || !newTableId} onClick={() => void handleCreate()}>
                Create board
              </button>
            </div>
          </div>
        </section>
      ) : null}

      {boardData ? (
        <div className="row g-3">
          {boardData.lanes.map((lane) => (
            <div className="col-md-4" key={lane.value}>
              <div className="panel h-100">
                <div className="d-flex justify-content-between align-items-center mb-2">
                  <strong>{lane.value}</strong>
                  <span className="badge text-bg-light">{lane.cards.length}</span>
                </div>
                <div className="d-flex flex-column gap-2">
                  {lane.cards.map((card) => (
                    <div key={card.id} className="border rounded p-2">
                      <div className="fw-semibold small">{card.number || card.id.slice(0, 8)}</div>
                      <div className="small text-secondary mb-2">{card.summary || "(no summary)"}</div>
                      <select
                        className="form-select form-select-sm mb-2"
                        aria-label={`Move ${card.number || card.id}`}
                        value={lane.value}
                        disabled={busy}
                        onChange={(e) => void handleMove(card.id, e.target.value)}
                      >
                        {boardData.lanes.map((opt) => (
                          <option key={opt.value} value={opt.value}>Move to: {opt.value}</option>
                        ))}
                      </select>
                      {editingCardId === card.id ? (
                        <div className="border-top pt-2 mt-2">
                          <input
                            className="form-control form-control-sm mb-1"
                            placeholder="Summary"
                            value={editSummary}
                            onChange={(e) => setEditSummary(e.target.value)}
                          />
                          <input
                            className="form-control form-control-sm mb-1"
                            placeholder="Add work note / comment"
                            value={editComment}
                            onChange={(e) => setEditComment(e.target.value)}
                          />
                          <div className="d-flex gap-1">
                            <button type="button" className="btn btn-accent btn-sm" disabled={busy} onClick={() => void handleQuickSave(card.id)}>Save</button>
                            <button type="button" className="btn btn-outline-secondary btn-sm" onClick={() => setEditingCardId(null)}>Cancel</button>
                          </div>
                        </div>
                      ) : (
                        <button
                          type="button"
                          className="btn btn-outline-secondary btn-sm w-100"
                          onClick={() => {
                            setEditingCardId(card.id);
                            setEditSummary(card.summary || "");
                            setEditComment("");
                          }}
                        >
                          Quick edit / comment
                        </button>
                      )}
                    </div>
                  ))}
                </div>
              </div>
            </div>
          ))}
          {boardData.lanes.length === 0 ? (
            <p className="text-secondary small">No records found for this board.</p>
          ) : null}
        </div>
      ) : (
        <p className="text-secondary">Select or create a visual task board.</p>
      )}
    </AppShell>
  );
}
