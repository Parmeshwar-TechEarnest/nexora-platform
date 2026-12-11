import { createContext, useContext, useEffect, useMemo, useState } from "react";
import type { ReactNode } from "react";
import { acceptSignOn, fetchCurrentUser, login as loginRequest, logout as logoutRequest, verifyMfa as verifyMfaRequest } from "./api";
import type { CurrentUser } from "./api";

type AuthStatus = "checking" | "anonymous" | "authenticated";

type AuthContextValue = {
  status: AuthStatus;
  user: CurrentUser | null;
  login: (instanceSlug: string, username: string, password: string) => Promise<void>;
  verifyMfa: (code: string) => Promise<void>;
  acceptProof: (body: { instance: string; username: string; expires: number; proof: string }) => Promise<void>;
  logout: () => Promise<void>;
};

const AuthContext = createContext<AuthContextValue | null>(null);

export function AuthProvider({ children }: { children: ReactNode }) {
  const [status, setStatus] = useState<AuthStatus>("checking");
  const [user, setUser] = useState<CurrentUser | null>(null);

  useEffect(() => {
    let active = true;
    fetchCurrentUser()
      .then((current) => {
        if (!active) {
          return;
        }
        setUser(current);
        setStatus(current ? "authenticated" : "anonymous");
      })
      .catch(() => {
        if (!active) {
          return;
        }
        setUser(null);
        setStatus("anonymous");
      });
    return () => {
      active = false;
    };
  }, []);

  const value = useMemo<AuthContextValue>(
    () => ({
      status,
      user,
      async login(instanceSlug: string, username: string, password: string) {
        const current = await loginRequest(instanceSlug, username, password);
        setUser(current);
        setStatus("authenticated");
      },
      async verifyMfa(code: string) {
        const current = await verifyMfaRequest(code);
        setUser(current);
        setStatus("authenticated");
      },
      async acceptProof(body: { instance: string; username: string; expires: number; proof: string }) {
        const current = await acceptSignOn(body);
        setUser(current);
        setStatus("authenticated");
      },
      async logout() {
        await logoutRequest();
        setUser(null);
        setStatus("anonymous");
      },
    }),
    [status, user],
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth(): AuthContextValue {
  const context = useContext(AuthContext);
  if (!context) {
    throw new Error("useAuth must be used within AuthProvider");
  }
  return context;
}
