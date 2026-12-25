import { Navigate, Route, Routes, useLocation } from "react-router-dom";
import { AppShell } from "./components/layout/AppShell";
import { hasLiveAccessToken } from "./lib/auth";
import Login from "./pages/Login";
import Dashboard from "./pages/Dashboard";
import Connections from "./pages/Connections";
import MCPServers from "./pages/MCPServers";
import Schemas from "./pages/Schemas";
import Policies from "./pages/Policies";
import Prompts from "./pages/Prompts";
import Workflows from "./pages/Workflows";
import WorkflowStudio from "./pages/WorkflowStudio";
import WorkflowDetail from "./pages/WorkflowDetail";
import WorkflowRuns from "./pages/WorkflowRuns";
import WorkflowRunDetail from "./pages/WorkflowRunDetail";
import Knowledge from "./pages/Knowledge";
import RagEvaluation from "./pages/RagEvaluation";
import Documents from "./pages/Documents";
import Auth from "./pages/Auth";
import Monitoring from "./pages/Monitoring";
import Projects from "./pages/Projects";
import Sessions from "./pages/Sessions";
import SessionDetail from "./pages/SessionDetail";
import ChatFeedback from "./pages/ChatFeedback";
import Chat from "./pages/Chat";
import ContextRecipes from "./pages/ContextRecipes";
import DomainConfigs from "./pages/DomainConfigs";
import Pronunciations from "./pages/Pronunciations";
import ScheduledJobs from "./pages/ScheduledJobs";
import Skills from "./pages/Skills";
import PromptTemplates from "./pages/PromptTemplates";
import Tenants from "./pages/platform/Tenants";
import Subscriptions from "./pages/platform/Subscriptions";
import PlatformMonitoring from "./pages/platform/PlatformMonitoring";
import ApiKeys from "./pages/platform/ApiKeys";
import CliAccountTokens from "./pages/platform/CliAccountTokens";
import PlatformSettings from "./pages/platform/PlatformSettings";
import PlatformSkillBundles from "./pages/platform/PlatformSkillBundles";

// 메뉴를 옮길 때마다 다시 확인해야 머무는 동안 만료된 로그인도 걸러진다.
function RequireLogin() {
  useLocation();
  if (!hasLiveAccessToken()) return <Navigate to="/login" replace />;
  return <AppShell />;
}

export default function App() {
  return (
    <Routes>
      <Route path="login" element={<Login />} />
      <Route element={<RequireLogin />}>
        <Route index element={<Dashboard />} />
        <Route path="connections" element={<Connections />} />
        <Route path="mcp-servers" element={<MCPServers />} />
        <Route path="schemas" element={<Schemas />} />
        <Route path="policies" element={<Policies />} />
        <Route path="prompts" element={<Prompts />} />
        <Route path="workflows" element={<Workflows />} />
        <Route path="workflows/new" element={<WorkflowStudio />} />
        <Route path="workflows/:id" element={<WorkflowDetail />} />
        <Route path="workflows/:id/edit" element={<WorkflowStudio />} />
        <Route path="workflow-runs" element={<WorkflowRuns />} />
        <Route path="workflow-runs/:runId" element={<WorkflowRunDetail />} />
        <Route path="knowledge" element={<Knowledge />} />
        <Route path="rag-evaluation" element={<RagEvaluation />} />
        <Route path="documents" element={<Documents />} />
        <Route path="projects" element={<Projects />} />
        <Route path="auth" element={<Auth />} />
        <Route path="sessions" element={<Sessions />} />
        <Route path="sessions/:id" element={<SessionDetail />} />
        <Route path="chat-feedback" element={<ChatFeedback />} />
        <Route path="chat" element={<Chat />} />
        <Route path="chat/:sessionId" element={<Chat />} />
        <Route path="context-recipes" element={<ContextRecipes />} />
        <Route path="domain-configs" element={<DomainConfigs />} />
        <Route path="pronunciations" element={<Pronunciations />} />
        <Route path="scheduled-jobs" element={<ScheduledJobs />} />
        <Route path="skills" element={<Skills />} />
        <Route path="prompt-templates" element={<PromptTemplates />} />
        <Route path="monitoring" element={<Monitoring />} />
        <Route path="platform">
          <Route index element={<Navigate to="tenants" replace />} />
          <Route path="tenants" element={<Tenants />} />
          <Route path="subscriptions" element={<Subscriptions />} />
          <Route path="api-keys" element={<ApiKeys />} />
          <Route path="cli-account-tokens" element={<CliAccountTokens />} />
          <Route path="monitoring" element={<PlatformMonitoring />} />
          <Route path="skill-bundles" element={<PlatformSkillBundles />} />
          <Route path="settings" element={<PlatformSettings />} />
        </Route>
        <Route path="*" element={<Navigate to="/" replace />} />
      </Route>
    </Routes>
  );
}
