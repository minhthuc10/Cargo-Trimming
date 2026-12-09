import { AppShell } from "@/components/AppShell";
import { AppProvider } from "@/store/AppContext";

export function App() {
  return (
    <AppProvider>
      <AppShell />
    </AppProvider>
  );
}

export default App;
