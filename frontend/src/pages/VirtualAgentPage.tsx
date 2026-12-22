import { useEffect, useState } from "react";
import { fetchVaConversations, fetchVaMessages, sendVaChat } from "../api";
import type { VaConversationRecord, VaMessageRecord } from "../api";
import { AppShell } from "../components/AppShell";

const QUICK_TOPICS = [
  "I need to reset my password",
  "Request a new laptop from catalog",
  "Search knowledge base for policy",
  "Report an incident",
];

export function VirtualAgentPage() {
  const [conversations, setConversations] = useState<VaConversationRecord[]>([]);
  const [selectedId, setSelectedId] = useState<string>("");
  const [messages, setMessages] = useState<VaMessageRecord[]>([]);
  const [input, setInput] = useState("");
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  async function reload(keepId?: string) {
    const list = await fetchVaConversations();
    setConversations(list);
    const targetId = keepId || (selectedId && list.some((c) => c.id === selectedId) ? selectedId : list[0]?.id ?? "");
    setSelectedId(targetId);
    if (targetId) {
      const msgs = await fetchVaMessages(targetId);
      setMessages(msgs);
    } else {
      setMessages([]);
    }
  }

  useEffect(() => {
    reload().catch((caught: unknown) => setError(caught instanceof Error ? caught.message : "Unable to load Virtual Agent"));
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  useEffect(() => {
    if (!selectedId) {
      setMessages([]);
      return;
    }
    fetchVaMessages(selectedId)
      .then(setMessages)
      .catch((caught: unknown) => setError(caught instanceof Error ? caught.message : "Unable to load messages"));
  }, [selectedId]);

  async function handleSend(text: string) {
    if (!text.trim()) return;
    setBusy(true);
    setError(null);
    try {
      const res = await sendVaChat(text.trim(), selectedId || undefined);
      setInput("");
      await reload(res.conversationId);
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "Unable to send message");
    } finally {
      setBusy(false);
    }
  }

  return (
    <AppShell>
      {error ? <div className="alert alert-danger">{error}</div> : null}
      <div className="mb-3">
        <h1 className="h4 mb-0">Virtual Agent</h1>
        <p className="text-secondary small mb-0">Interactive assistant for password resets, catalog requests, knowledge lookup, and incident triage.</p>
      </div>

      <div className="studio-grid">
        <section className="panel">
          <div className="d-flex justify-content-between align-items-center mb-2">
            <h2 className="h5 mb-0">Conversations</h2>
            <button type="button" className="btn btn-outline-secondary btn-sm" onClick={() => { setSelectedId(""); setMessages([]); }}>
              New chat
            </button>
          </div>
          <div className="list-group">
            {conversations.map((c) => (
              <button
                key={c.id}
                type="button"
                className={`list-group-item list-group-item-action ${c.id === selectedId ? "active" : ""}`}
                onClick={() => setSelectedId(c.id)}
              >
                <div className="fw-semibold small">{c.topic}</div>
                <small>{c.status}</small>
              </button>
            ))}
            {conversations.length === 0 ? <div className="text-secondary small">No conversations yet.</div> : null}
          </div>
        </section>

        <section className="panel">
          <h2 className="h5">Chat</h2>
          <div className="d-flex flex-wrap gap-2 mb-3">
            {QUICK_TOPICS.map((topic) => (
              <button key={topic} type="button" className="btn btn-outline-primary btn-sm" disabled={busy} onClick={() => void handleSend(topic)}>
                {topic}
              </button>
            ))}
          </div>

          <div className="border rounded p-3 mb-3 bg-light" style={{ minHeight: 240, maxHeight: 380, overflowY: "auto" }}>
            {messages.map((m) => (
              <div key={m.id} className={`mb-2 ${m.sender === "USER" ? "text-end" : ""}`}>
                <span className={`badge ${m.sender === "USER" ? "text-bg-primary" : "text-bg-secondary"} me-1`}>
                  {m.sender}
                </span>
                <span className="small">{m.message}</span>
              </div>
            ))}
            {messages.length === 0 ? (
              <p className="text-secondary small mb-0">Pick a quick topic above or type a message below to start.</p>
            ) : null}
          </div>

          <div className="d-flex gap-2">
            <input
              className="form-control form-control-sm"
              placeholder="Ask the Virtual Agent..."
              value={input}
              onChange={(e) => setInput(e.target.value)}
              onKeyDown={(e) => {
                if (e.key === "Enter") {
                  void handleSend(input);
                }
              }}
            />
            <button type="button" className="btn btn-accent btn-sm" disabled={busy || !input.trim()} onClick={() => void handleSend(input)}>
              Send
            </button>
          </div>
        </section>
      </div>
    </AppShell>
  );
}
