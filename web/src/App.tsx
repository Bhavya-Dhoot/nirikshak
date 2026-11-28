import { BrowserRouter, Navigate, Route, Routes } from "react-router-dom";
import { AppProvider, useApp } from "./hooks/app";
import { Shell } from "./components/Shell";
import { LoadingState } from "./components/States";
import Join from "./pages/Join";
import Feed from "./pages/Feed";
import Batch from "./pages/Batch";
import Capa from "./pages/Capa";
import Digest from "./pages/Digest";
import Ledger from "./pages/Ledger";
import Routing from "./pages/Routing";
import Eval from "./pages/Eval";
import About from "./pages/About";
import "./styles/global.css";

function Gate() {
  const { session, sessionLoading } = useApp();
  if (sessionLoading) return <div className="center-page"><LoadingState label="Checking your session" /></div>;
  return (
    <Routes>
      <Route path="/join" element={session ? <Navigate to="/" replace /> : <Join />} />
      <Route element={session ? <Shell /> : <Navigate to="/join" replace />}>
        <Route index element={<Feed />} />
        <Route path="batch/:batchId" element={<Batch />} />
        <Route path="capa" element={<Capa />} />
        <Route path="capa/:capaId" element={<Capa />} />
        <Route path="digest" element={<Digest />} />
        <Route path="ledger" element={<Ledger />} />
        <Route path="routing" element={<Routing />} />
        <Route path="eval" element={<Eval />} />
        <Route path="about" element={<About />} />
        <Route path="*" element={<Navigate to="/" replace />} />
      </Route>
    </Routes>
  );
}

export default function App() {
  return (
    <BrowserRouter>
      <AppProvider>
        <Gate />
      </AppProvider>
    </BrowserRouter>
  );
}
