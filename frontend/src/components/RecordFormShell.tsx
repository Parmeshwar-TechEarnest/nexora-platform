import type { FormEvent, ReactNode } from "react";

type Props = {
  title: string;
  mode: "create" | "update";
  tableLabel: string;
  pending?: boolean;
  formError?: string | null;
  canCustomizeLayout?: boolean;
  onCustomizeLayout?: () => void;
  onCancel: () => void;
  onSave: () => void;
  onSaveAndNew?: () => void;
  onDelete?: () => void;
  secondaryActions?: ReactNode;
  children: ReactNode;
  related?: ReactNode;
};

/** TechEarnest CRM ZohoCreate / record edit shell. */
export function RecordFormShell({
  title,
  mode,
  tableLabel,
  pending = false,
  formError,
  canCustomizeLayout,
  onCustomizeLayout,
  onCancel,
  onSave,
  onSaveAndNew,
  onDelete,
  secondaryActions,
  children,
  related,
}: Props) {
  function requestCancel() {
    if (!window.confirm("Leave this form? Unsaved changes will be lost.")) {
      return;
    }
    onCancel();
  }

  function onSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    onSave();
  }

  return (
    <div className={`zoho-create-page ${mode === "update" ? "is-update" : "is-create"}`}>
      <div className="zoho-create-topbar">
        <div className="zoho-create-topbar-left">
          <button className="zoho-record-back" type="button" aria-label={`Back to ${tableLabel}`} onClick={requestCancel}>
            ‹
          </button>
          <div>
            <p className="zoho-create-entity">{tableLabel}</p>
            <h1 className="zoho-create-title">{title}</h1>
          </div>
          {canCustomizeLayout && onCustomizeLayout ? (
            <button type="button" className="zoho-create-layout-link" onClick={onCustomizeLayout}>
              Edit page layout
            </button>
          ) : null}
        </div>
        <div className="zoho-create-topbar-actions">
          <button type="button" className="btn btn-outline-secondary btn-sm zoho-create-btn" onClick={requestCancel}>
            Cancel
          </button>
          {secondaryActions}
          {onDelete ? (
            <button type="button" className="btn btn-outline-danger btn-sm" disabled={pending} onClick={onDelete}>
              Delete
            </button>
          ) : null}
          {mode === "create" && onSaveAndNew ? (
            <button type="button" className="btn btn-outline-secondary btn-sm zoho-create-btn" disabled={pending} onClick={onSaveAndNew}>
              Save and New
            </button>
          ) : null}
          {mode === "update" ? (
            <button type="button" className="btn btn-outline-secondary btn-sm zoho-create-btn" disabled={pending} onClick={() => onSave()}>
              Save
            </button>
          ) : null}
          <button
            type="submit"
            form="record-form"
            className="btn btn-accent btn-sm zoho-create-btn zoho-create-btn--save"
            disabled={pending}
          >
            {pending ? "Saving…" : mode === "create" ? "Save" : "Update"}
          </button>
        </div>
      </div>

      <form id="record-form" className="zoho-create-form" noValidate onSubmit={onSubmit}>
        {formError ? <div className="alert alert-danger py-2 mx-4 mt-3 mb-0">{formError}</div> : null}
        <div className={`zoho-create-layout${related ? " has-activity" : ""}`}>
          <div className="zoho-create-fields">{children}</div>
          {related ? <div className="zoho-record-side">{related}</div> : null}
        </div>
      </form>
    </div>
  );
}

export function RecordFormSection({ title, children, hideTitle = false }: { title: string; children: ReactNode; hideTitle?: boolean }) {
  return (
    <section className="zoho-create-section" data-form-section={title}>
      {hideTitle ? null : <h2 className="zoho-create-section-title">{title}</h2>}
      <div className="zoho-create-grid">{children}</div>
    </section>
  );
}
