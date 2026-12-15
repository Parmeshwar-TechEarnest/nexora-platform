import { useCallback, useEffect, useMemo, useState } from "react";
import { Link } from "react-router-dom";
import { exportPeriodPayslipsCsv, fetchRecords, fetchTables, generatePayslips } from "../api";
import type { DataRecord, TableSummary } from "../api";
import { useAuth } from "../auth";
import { AppShell } from "../components/AppShell";

type Row = {
  id: string;
  values: Record<string, string>;
};

export function PayrollPage() {
  const { user } = useAuth();
  const [tables, setTables] = useState<TableSummary[]>([]);
  const [periods, setPeriods] = useState<Row[]>([]);
  const [earnings, setEarnings] = useState<Row[]>([]);
  const [deductions, setDeductions] = useState<Row[]>([]);
  const [payslips, setPayslips] = useState<Row[]>([]);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);

  const periodTable = useMemo(
    () => tables.find((table) => table.label === "Pay period" && table.applicationName === "Payroll engine"),
    [tables],
  );
  const earningTable = useMemo(
    () => tables.find((table) => table.label === "Earning code" && table.applicationName === "Payroll engine"),
    [tables],
  );
  const deductionTable = useMemo(
    () => tables.find((table) => table.label === "Deduction code" && table.applicationName === "Payroll engine"),
    [tables],
  );
  const payslipTable = useMemo(
    () => tables.find((table) => table.label === "Payslip" && table.applicationName === "Payroll engine"),
    [tables],
  );

  const reloadRecords = useCallback(() => {
    if (!periodTable || !earningTable || !deductionTable) {
      return;
    }
    const loads: Promise<DataRecord[]>[] = [
      fetchRecords(periodTable.id),
      fetchRecords(earningTable.id),
      fetchRecords(deductionTable.id),
    ];
    if (payslipTable) {
      loads.push(fetchRecords(payslipTable.id));
    }
    Promise.all(loads)
      .then((results) => {
        setPeriods(asRows(results[0]));
        setEarnings(asRows(results[1]));
        setDeductions(asRows(results[2]));
        setPayslips(payslipTable ? asRows(results[3] ?? []) : []);
      })
      .catch((caught: unknown) => setError(caught instanceof Error ? caught.message : "Unable to load payroll records"));
  }, [periodTable, earningTable, deductionTable, payslipTable]);

  useEffect(() => {
    fetchTables()
      .then(setTables)
      .catch((caught: unknown) => setError(caught instanceof Error ? caught.message : "Unable to load payroll tables"));
  }, []);

  useEffect(() => {
    reloadRecords();
  }, [reloadRecords]);

  const staff = Boolean(user && (user.roles.includes("ADMIN") || user.roles.includes("HR_AGENT")));

  return (
    <AppShell>
      <div className="list-banner hr-banner">
        <div>
          <p className="eyebrow">Payroll</p>
          <h1>Payroll engine</h1>
        </div>
        <p className="hr-banner-note">
          Open pay periods, maintain earning / deduction codes, and generate payslips from employee profiles.
        </p>
      </div>
      {error ? <div className="alert alert-danger">{error}</div> : null}
      {notice ? <div className="alert alert-success">{notice}</div> : null}
      {!periodTable || !earningTable || !deductionTable ? (
        <section className="empty-panel">
          <h2 className="h5">Payroll not installed</h2>
          <p className="mb-0 text-secondary">
            An admin must enable <strong>PAYR</strong> in Instance Manager and install <strong>Payroll engine</strong> from Admin.
          </p>
        </section>
      ) : (
        <>
          <section className="panel">
            <div className="d-flex flex-wrap justify-content-between align-items-center gap-2 mb-2">
              <h2 className="h5 mb-0">Pay periods <span className="sn-count">{periods.length}</span></h2>
              {staff && periodTable ? (
                <Link className="btn btn-sm btn-accent" to={`/tables/${periodTable.id}`}>Open list</Link>
              ) : null}
            </div>
            {periods.length === 0 ? (
              <p className="text-secondary mb-0">No periods yet.</p>
            ) : (
              <ul className="hr-cases mb-0">
                {periods.map((row) => (
                  <li key={row.id}>
                    <div className="d-flex flex-wrap align-items-center justify-content-between gap-2">
                      <div>
                        <Link to={`/tables/${periodTable.id}?open=${row.id}`}>
                          <span className="hr-case-number">{row.values.name || row.id.slice(0, 8)}</span>
                          <strong>{row.values.status || "—"}</strong>
                        </Link>
                        <span className="hr-case-for">
                          {[row.values.start_date, row.values.end_date].filter(Boolean).join(" → ")}
                          {row.values.pay_date ? ` · pay ${row.values.pay_date}` : ""}
                        </span>
                      </div>
                      {staff && payslipTable ? (
                        <div className="d-flex flex-wrap gap-2">
                          <button
                            type="button"
                            className="btn btn-sm btn-accent"
                            disabled={submitting}
                            onClick={() => {
                              setSubmitting(true);
                              setError(null);
                              setNotice(null);
                              generatePayslips(row.id)
                                .then((result) => {
                                  setNotice(`Generated ${result.created} payslip(s); skipped ${result.skipped}`);
                                  reloadRecords();
                                })
                                .catch((caught: unknown) => {
                                  setError(caught instanceof Error ? caught.message : "Unable to generate payslips");
                                })
                                .finally(() => setSubmitting(false));
                            }}
                          >
                            Generate payslips
                          </button>
                          <button
                            type="button"
                            className="btn btn-sm btn-outline-secondary"
                            disabled={submitting}
                            onClick={() => {
                              setSubmitting(true);
                              setError(null);
                              setNotice(null);
                              exportPeriodPayslipsCsv(row.id)
                                .then(({ blob, fileName }) => {
                                  const url = URL.createObjectURL(blob);
                                  const anchor = document.createElement("a");
                                  anchor.href = url;
                                  anchor.download = fileName;
                                  anchor.click();
                                  URL.revokeObjectURL(url);
                                  setNotice(`Downloaded ${fileName}`);
                                })
                                .catch((caught: unknown) => {
                                  setError(caught instanceof Error ? caught.message : "Unable to export CSV");
                                })
                                .finally(() => setSubmitting(false));
                            }}
                          >
                            Export CSV
                          </button>
                        </div>
                      ) : null}
                    </div>
                  </li>
                ))}
              </ul>
            )}
            {staff && !payslipTable ? (
              <p className="text-secondary small mb-0 mt-2">Upgrade Payroll engine to version 2 to generate payslips.</p>
            ) : null}
          </section>
          {payslipTable ? (
            <section className="panel">
              <div className="d-flex flex-wrap justify-content-between align-items-center gap-2 mb-2">
                <h2 className="h5 mb-0">Payslips <span className="sn-count">{payslips.length}</span></h2>
                <Link className="btn btn-sm btn-outline-secondary" to={`/tables/${payslipTable.id}`}>Open list</Link>
              </div>
              {payslips.length === 0 ? (
                <p className="text-secondary mb-0">{staff ? "No payslips yet — generate for a period." : "No payslips for you yet."}</p>
              ) : (
                <ul className="hr-cases mb-0">
                  {payslips.map((row) => (
                    <li key={row.id}>
                      <Link to={`/tables/${payslipTable.id}?open=${row.id}`}>
                        <span className="hr-case-number">{row.values.number || row.id.slice(0, 8)}</span>
                        <strong>{row.values.short_description || "Payslip"}</strong>
                      </Link>
                      <span className="hr-case-for">
                        {row.values.status || "—"}
                        {row.values.gross_amount ? ` · gross ${row.values.gross_amount}` : ""}
                        {row.values.net_amount ? ` · net ${row.values.net_amount}` : ""}
                      </span>
                    </li>
                  ))}
                </ul>
              )}
            </section>
          ) : null}
          <section className="panel">
            <div className="d-flex flex-wrap justify-content-between align-items-center gap-2 mb-2">
              <h2 className="h5 mb-0">Earning codes <span className="sn-count">{earnings.length}</span></h2>
              {staff && earningTable ? (
                <Link className="btn btn-sm btn-outline-secondary" to={`/tables/${earningTable.id}`}>Open list</Link>
              ) : null}
            </div>
            {earnings.length === 0 ? (
              <p className="text-secondary mb-0">No earning codes yet.</p>
            ) : (
              <ul className="hr-cases mb-0">
                {earnings.map((row) => (
                  <li key={row.id}>
                    <Link to={`/tables/${earningTable.id}?open=${row.id}`}>
                      <span className="hr-case-number">{row.values.code}</span>
                      <strong>{row.values.name}</strong>
                    </Link>
                    <span className="hr-case-for">{row.values.type} · {row.values.enabled || "—"}</span>
                  </li>
                ))}
              </ul>
            )}
          </section>
          <section className="panel">
            <div className="d-flex flex-wrap justify-content-between align-items-center gap-2 mb-2">
              <h2 className="h5 mb-0">Deduction codes <span className="sn-count">{deductions.length}</span></h2>
              {staff && deductionTable ? (
                <Link className="btn btn-sm btn-outline-secondary" to={`/tables/${deductionTable.id}`}>Open list</Link>
              ) : null}
            </div>
            {deductions.length === 0 ? (
              <p className="text-secondary mb-0">No deduction codes yet.</p>
            ) : (
              <ul className="hr-cases mb-0">
                {deductions.map((row) => (
                  <li key={row.id}>
                    <Link to={`/tables/${deductionTable.id}?open=${row.id}`}>
                      <span className="hr-case-number">{row.values.code}</span>
                      <strong>{row.values.name}</strong>
                    </Link>
                    <span className="hr-case-for">{row.values.type} · {row.values.enabled || "—"}</span>
                  </li>
                ))}
              </ul>
            )}
          </section>
        </>
      )}
    </AppShell>
  );
}

function asRows(records: DataRecord[]): Row[] {
  return records.map((record) => ({ id: record.id, values: record.values }));
}
