import type { ReactNode } from "react";

type Props = {
  title: string;
  subtitle?: string;
  activeFilterCount?: number;
  filterOpen?: boolean;
  filterPanel?: ReactNode;
  toolbarLeft?: ReactNode;
  toolbarRight?: ReactNode;
  footerLeft?: ReactNode;
  footerRight?: ReactNode;
  children: ReactNode;
};

/** TechEarnest CRM ModuleListShell — list workspace chrome for dictionary tables. */
export function ModuleListShell({
  title,
  subtitle,
  activeFilterCount = 0,
  filterOpen = false,
  filterPanel,
  toolbarLeft,
  toolbarRight,
  footerLeft,
  footerRight,
  children,
}: Props) {
  return (
    <section
      className={`module-list-shell${activeFilterCount > 0 ? " has-active-filters" : ""}`}
      aria-labelledby="module-list-title"
    >
      <header className="module-list-toolbar">
        <div className="module-list-toolbar-row module-list-toolbar-row--title">
          <div className="module-list-heading">
            <div className="module-list-heading-text">
              <h1 className="module-list-title" id="module-list-title">{title}</h1>
              {subtitle ? <p className="module-list-subtitle">{subtitle}</p> : null}
            </div>
          </div>
        </div>
        {(toolbarLeft || toolbarRight) ? (
          <div className="module-list-toolbar-row module-list-toolbar-row--actions">
            <div className="module-list-toolbar-left" role="toolbar" aria-label={`${title} tools`}>
              {toolbarLeft}
            </div>
            <div className="module-list-toolbar-right">{toolbarRight}</div>
          </div>
        ) : null}
      </header>

      <div className={`module-list-body${filterOpen && filterPanel ? " with-filter" : ""}`}>
        {filterOpen && filterPanel ? (
          <aside className={`module-filter-panel${activeFilterCount > 0 ? " has-active-filters" : ""}`} aria-label="Filters">
            {filterPanel}
          </aside>
        ) : null}
        <div className="module-list-canvas" role="region" aria-label={`${title} records`}>
          <div className="module-list-canvas-inner">{children}</div>
        </div>
      </div>

      {(footerLeft || footerRight) ? (
        <footer className="module-list-footer">
          <div className="module-list-footer-left">{footerLeft}</div>
          <div className="module-list-footer-right">{footerRight}</div>
        </footer>
      ) : null}
    </section>
  );
}
