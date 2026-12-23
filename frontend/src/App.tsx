import { useEffect, useState } from "react";
import { BrowserRouter, Navigate, Route, Routes } from "react-router-dom";
import { fetchBranding } from "./api";
import { AuthProvider, useAuth } from "./auth";
import { resolveDefaultHome } from "./branding";
import { PortalPage } from "./pages/PortalPage";
import { PayrollPage } from "./pages/PayrollPage";
import { HrisPage } from "./pages/HrisPage";
import { CatalogPage } from "./pages/CatalogPage";
import { InboxPage } from "./pages/InboxPage";
import { GroupsPage } from "./pages/GroupsPage";
import { AdminHomePage } from "./pages/AdminHomePage";
import { BrandingPage } from "./pages/BrandingPage";
import { PortalAdminPage } from "./pages/PortalAdminPage";
import { JourneyDesignerPage } from "./pages/JourneyDesignerPage";
import { HomePage } from "./pages/HomePage";
import { HrsdPage } from "./pages/HrsdPage";
import { InstanceManagerPage } from "./pages/InstanceManagerPage";
import { LoginPage } from "./pages/LoginPage";
import { OperatorLoginPage } from "./pages/OperatorLoginPage";
import { PasswordPage } from "./pages/PasswordPage";
import { MfaPage } from "./pages/MfaPage";
import { PeoplePage } from "./pages/PeoplePage";
import { PropertiesPage } from "./pages/PropertiesPage";
import { AssignmentRulesPage } from "./pages/AssignmentRulesPage";
import { AtfPage } from "./pages/AtfPage";
import { AttendancePage } from "./pages/AttendancePage";
import { GlobalSearchPage } from "./pages/GlobalSearchPage";
import { GrcPage } from "./pages/GrcPage";
import { ItamPage } from "./pages/ItamPage";
import { ItomPage } from "./pages/ItomPage";
import { ItsmPage } from "./pages/ItsmPage";
import { CalendarsPage } from "./pages/CalendarsPage";
import { CmdbPage } from "./pages/CmdbPage";
import { DashboardsPage } from "./pages/DashboardsPage";
import { EventsPage } from "./pages/EventsPage";
import { SchemaPage } from "./pages/SchemaPage";
import { ScriptsPage } from "./pages/ScriptsPage";
import { SecurityPage } from "./pages/SecurityPage";
import { TransformMapPage } from "./pages/TransformMapPage";
import { VirtualAgentPage } from "./pages/VirtualAgentPage";
import { VtbPage } from "./pages/VtbPage";
import { ReportsPage } from "./pages/ReportsPage";
import { SignOnPage } from "./pages/SignOnPage";
import { JobsPage } from "./pages/JobsPage";
import { IntegrationPage } from "./pages/IntegrationPage";
import { ApiKeysPage } from "./pages/ApiKeysPage";
import { CatalogStudioPage } from "./pages/CatalogStudioPage";
import { FlowStudioPage } from "./pages/FlowStudioPage";
import { KnowledgeStudioPage } from "./pages/KnowledgeStudioPage";
import { StudioHomePage } from "./pages/StudioHomePage";
import { TableBuilderPage } from "./pages/TableBuilderPage";
import { TablePage } from "./pages/TablePage";
import { TablesPage } from "./pages/TablesPage";

function RootRedirect() {
  const { status, user } = useAuth();
  const [target, setTarget] = useState<string | null>(null);

  useEffect(() => {
    if (!user) {
      setTarget(null);
      return;
    }
    let active = true;
    fetchBranding()
      .then((branding) => {
        if (active) {
          setTarget(resolveDefaultHome(user, branding));
        }
      })
      .catch(() => {
        if (active) {
          setTarget(resolveDefaultHome(user, null));
        }
      });
    return () => {
      active = false;
    };
  }, [user]);

  if (status === "checking") {
    return <p className="page-status">Loading…</p>;
  }
  if (!user) {
    return <Navigate to="/login" replace />;
  }
  if (!target) {
    return <p className="page-status">Loading…</p>;
  }
  return <Navigate to={target} replace />;
}

export default function App() {
  return (
    <AuthProvider>
      <BrowserRouter>
        <Routes>
          <Route path="/operator/login" element={<OperatorLoginPage />} />
          <Route path="/operator" element={<InstanceManagerPage />} />
          <Route path="/login" element={<LoginPage />} />
          <Route path="/" element={<RootRedirect />} />
          <Route path="/home" element={<HomePage />} />
          <Route path="/admin" element={<AdminHomePage />} />
          <Route path="/admin/branding" element={<BrandingPage />} />
          <Route path="/admin/portal" element={<PortalAdminPage />} />
          <Route path="/admin/journeys" element={<JourneyDesignerPage />} />
          <Route path="/studio" element={<StudioHomePage />} />
          <Route path="/studio/catalog" element={<CatalogStudioPage />} />
          <Route path="/studio/knowledge" element={<KnowledgeStudioPage />} />
          <Route path="/studio/flows" element={<FlowStudioPage />} />
          <Route path="/studio/flow" element={<FlowStudioPage />} />
          <Route path="/studio/flow-designer" element={<FlowStudioPage />} />
          <Route path="/studio/flowdesigner" element={<FlowStudioPage />} />
          <Route path="/flow-designer" element={<FlowStudioPage />} />
          <Route path="/flowdesigner" element={<FlowStudioPage />} />
          <Route path="/portal" element={<PortalPage />} />
          <Route path="/apps/hrsd" element={<HrsdPage />} />
          <Route path="/apps/payroll" element={<PayrollPage />} />
          <Route path="/apps/hris" element={<HrisPage />} />
          <Route path="/journeys" element={<JourneyDesignerPage />} />
          <Route path="/catalog" element={<CatalogPage />} />
          <Route path="/inbox" element={<InboxPage />} />
          <Route path="/people" element={<PeoplePage />} />
          <Route path="/password" element={<PasswordPage />} />
          <Route path="/mfa" element={<MfaPage />} />
          <Route path="/properties" element={<PropertiesPage />} />
          <Route path="/sign-on" element={<SignOnPage />} />
          <Route path="/jobs" element={<JobsPage />} />
          <Route path="/integration" element={<IntegrationPage />} />
          <Route path="/api-keys" element={<ApiKeysPage />} />
          <Route path="/assignment-rules" element={<AssignmentRulesPage />} />
          <Route path="/atf" element={<AtfPage />} />
          <Route path="/attendance" element={<AttendancePage />} />
          <Route path="/global-search" element={<GlobalSearchPage />} />
          <Route path="/grc" element={<GrcPage />} />
          <Route path="/itam" element={<ItamPage />} />
          <Route path="/itom" element={<ItomPage />} />
          <Route path="/itsm" element={<ItsmPage />} />
          <Route path="/calendars" element={<CalendarsPage />} />
          <Route path="/cmdb" element={<CmdbPage />} />
          <Route path="/dashboards" element={<DashboardsPage />} />
          <Route path="/events" element={<EventsPage />} />
          <Route path="/schema" element={<SchemaPage />} />
          <Route path="/scripts" element={<ScriptsPage />} />
          <Route path="/security" element={<SecurityPage />} />
          <Route path="/transform-maps" element={<TransformMapPage />} />
          <Route path="/va" element={<VirtualAgentPage />} />
          <Route path="/vtb" element={<VtbPage />} />
          <Route path="/reports" element={<ReportsPage />} />
          <Route path="/groups" element={<GroupsPage />} />
          <Route path="/tables" element={<TablesPage />} />
          <Route path="/tables/new" element={<TableBuilderPage />} />
          <Route path="/tables/:tableId" element={<TablePage mode="work" />} />
          <Route path="/studio/tables/:tableId" element={<TablePage mode="studio" />} />
          <Route path="*" element={<Navigate to="/" replace />} />
        </Routes>
      </BrowserRouter>
    </AuthProvider>
  );
}
