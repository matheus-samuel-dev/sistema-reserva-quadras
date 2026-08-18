import { createContext, PropsWithChildren, useCallback, useContext, useEffect, useMemo, useRef, useState } from 'react';
import { Navigate, useLocation } from 'react-router-dom';
import { useAppData } from './AppDataContext';
import { ApiRequestError, getCurrentUser, localDemoEnabled, loginWithApi, registerWithApi, remoteApiEnabled } from '../lib/api';
import type { Role, User } from '../lib/types';

interface AuthContextValue {
  user: User | null;
  token: string | null;
  login: (email: string, password: string) => Promise<User>;
  register: (input: { name: string; email: string; password: string; confirmation: string; phone?: string }) => Promise<User>;
  logout: () => void;
  switchAccount: (role: Role) => Promise<User>;
  sessionSource: 'api' | 'demo';
  isRestoringSession: boolean;
  sessionExpired: boolean;
  dismissSessionExpired: () => void;
  updateSessionUser: (user: User) => void;
}

const SESSION_KEY = 'playspace-session-v2';
const LEGACY_SESSION_KEY = 'playspace-session-v1';
const AuthContext = createContext<AuthContextValue | null>(null);

const clearStoredSession = () => {
  localStorage.removeItem(SESSION_KEY);
  localStorage.removeItem(LEGACY_SESSION_KEY);
};

const assertCurrentOperation = (operation: number, current: number) => {
  if (operation !== current) {
    throw new DOMException('A solicitação de acesso foi substituída por uma sessão mais recente.', 'AbortError');
  }
};

const readSession = () => {
  try {
    const stored = localStorage.getItem(SESSION_KEY) || localStorage.getItem(LEGACY_SESSION_KEY);
    return stored ? JSON.parse(stored) as { user?: User; token?: string; source?: 'api' | 'demo' } : null;
  } catch {
    return null;
  }
};

export function AuthProvider({ children }: PropsWithChildren) {
  const { state: appState, demoCredentials, hydrateFromApi, registerDemoUser, resetSessionData } = useAppData();
  const initialSession = useMemo(readSession, []);
  const initialSource = initialSession?.source ?? (initialSession?.token?.startsWith('demo-') ? 'demo' : 'api');
  const initialSessionAllowed = Boolean(initialSession?.user && initialSession?.token)
    && (initialSource === 'api' ? remoteApiEnabled : localDemoEnabled);
  const [user, setUser] = useState<User | null>(() => initialSessionAllowed ? initialSession?.user ?? null : null);
  const [token, setToken] = useState<string | null>(() => initialSessionAllowed ? initialSession?.token ?? null : null);
  const [sessionSource, setSessionSource] = useState<'api' | 'demo'>(() => initialSessionAllowed ? initialSource : 'demo');
  const [sessionExpired, setSessionExpired] = useState(false);
  const [isRestoringSession, setIsRestoringSession] = useState(initialSessionAllowed && initialSource === 'api');
  const hydratedToken = useRef<string | null>(null);
  const tokenRef = useRef<string | null>(initialSessionAllowed ? initialSession?.token ?? null : null);
  const authGeneration = useRef(0);

  const beginSessionTransition = useCallback(() => {
    const generation = ++authGeneration.current;
    tokenRef.current = null;
    hydratedToken.current = null;
    clearStoredSession();
    setUser(null);
    setToken(null);
    setSessionSource('demo');
    setSessionExpired(false);
    setIsRestoringSession(false);
    resetSessionData();
    return generation;
  }, [resetSessionData]);

  const commitSession = useCallback((nextUser: User, nextToken: string, source: 'api' | 'demo') => {
    tokenRef.current = nextToken;
    hydratedToken.current = nextToken;
    setUser(nextUser);
    setToken(nextToken);
    setSessionSource(source);
    setSessionExpired(false);
  }, []);

  useEffect(() => {
    if (user && token) {
      localStorage.setItem(SESSION_KEY, JSON.stringify({ user, token, source: sessionSource }));
      localStorage.removeItem(LEGACY_SESSION_KEY);
    } else {
      clearStoredSession();
    }
  }, [sessionSource, token, user]);

  useEffect(() => {
    const expire = (event: Event) => {
      const expiredToken = (event as CustomEvent<{ token?: string }>).detail?.token;
      if (expiredToken && expiredToken !== tokenRef.current) return;
      beginSessionTransition();
      setSessionExpired(true);
    };
    window.addEventListener('playspace:session-expired', expire);
    return () => window.removeEventListener('playspace:session-expired', expire);
  }, [beginSessionTransition]);

  useEffect(() => {
    if (!initialSessionAllowed) clearStoredSession();
  }, [initialSessionAllowed]);

  useEffect(() => {
    if (!remoteApiEnabled || !token || !user || sessionSource !== 'api' || hydratedToken.current === token) return;
    const generation = ++authGeneration.current;
    hydratedToken.current = token;
    resetSessionData();
    getCurrentUser(token)
      .then(async (current) => {
        if (generation !== authGeneration.current) return;
        await hydrateFromApi(token, current);
        if (generation !== authGeneration.current) return;
        setUser(current);
        setIsRestoringSession(false);
      })
      .catch(() => {
        if (generation !== authGeneration.current) return;
        beginSessionTransition();
        setSessionExpired(true);
      });
  }, [beginSessionTransition, hydrateFromApi, resetSessionData, sessionSource, token, user]);

  const value = useMemo<AuthContextValue>(
    () => ({
      user,
      token,
      login: async (email, password) => {
        const normalizedEmail = email.trim().toLowerCase();
        const generation = beginSessionTransition();

        if (remoteApiEnabled) {
          try {
            const authenticated = await loginWithApi(normalizedEmail, password);
            assertCurrentOperation(generation, authGeneration.current);
            await hydrateFromApi(authenticated.token, authenticated.user);
            assertCurrentOperation(generation, authGeneration.current);
            commitSession(authenticated.user, authenticated.token, 'api');
            return authenticated.user;
          } catch (error) {
            if (error instanceof DOMException && error.name === 'AbortError') throw error;
            const apiUnavailable = error instanceof ApiRequestError && (error.status === 0 || error.status >= 500);
            if (apiUnavailable) throw new Error('Não foi possível conectar ao PlaySpace. Verifique se a API está disponível e tente novamente.');
            throw error;
          }
        }

        if (!localDemoEnabled) throw new Error('O modo de demonstração local não está habilitado nesta execução.');
        assertCurrentOperation(generation, authGeneration.current);
        const found = appState.users.find((candidate) => candidate.email.toLowerCase() === normalizedEmail);
        const passwordOverrides = JSON.parse(localStorage.getItem('playspace-demo-passwords-v1') || '{}') as Record<string, string>;
        const expectedPassword = passwordOverrides[normalizedEmail] ?? demoCredentials[normalizedEmail as keyof typeof demoCredentials];
        if (!found || !found.active || !expectedPassword || password !== expectedPassword) throw new Error('Credenciais inválidas ou usuário inativo.');
        const generatedToken = `demo-jwt-${found.role.toLowerCase()}-${Date.now()}`;
        commitSession(found, generatedToken, 'demo');
        return found;
      },
      register: async (input) => {
        const normalizedEmail = input.email.trim().toLowerCase();
        const generation = beginSessionTransition();
        if (remoteApiEnabled) {
          try {
            const authenticated = await registerWithApi({ ...input, email: normalizedEmail });
            assertCurrentOperation(generation, authGeneration.current);
            await hydrateFromApi(authenticated.token, authenticated.user);
            assertCurrentOperation(generation, authGeneration.current);
            commitSession(authenticated.user, authenticated.token, 'api');
            return authenticated.user;
          } catch (error) {
            if (error instanceof DOMException && error.name === 'AbortError') throw error;
            const apiUnavailable = error instanceof ApiRequestError && (error.status === 0 || error.status >= 500);
            if (apiUnavailable) throw new Error('Não foi possível conectar ao PlaySpace. Verifique se a API está disponível e tente novamente.');
            throw error;
          }
        }
        if (!localDemoEnabled) throw new Error('O modo de demonstração local não está habilitado nesta execução.');
        assertCurrentOperation(generation, authGeneration.current);
        const created = registerDemoUser({ name: input.name, email: normalizedEmail, password: input.password, phone: input.phone });
        commitSession(created, `demo-jwt-cliente-${Date.now()}`, 'demo');
        return created;
      },
      logout: () => {
        beginSessionTransition();
      },
      switchAccount: async (role) => {
        const email = role === 'ADMIN' ? 'admin@playspace.com' : 'cliente@playspace.com';
        const password = role === 'ADMIN' ? 'Admin@123' : 'Cliente@123';
        const normalizedEmail = email.toLowerCase();

        if (sessionSource === 'demo') {
          const found = appState.users.find((candidate) => candidate.email.toLowerCase() === normalizedEmail);
          if (!found || !found.active) throw new Error('Conta demo indisponível.');
          const generatedToken = `demo-jwt-${found.role.toLowerCase()}-${Date.now()}`;
          commitSession(found, generatedToken, 'demo');
          return found;
        }

        const generation = beginSessionTransition();

        if (remoteApiEnabled) {
          try {
            const authenticated = await loginWithApi(normalizedEmail, password);
            assertCurrentOperation(generation, authGeneration.current);
            await hydrateFromApi(authenticated.token, authenticated.user);
            assertCurrentOperation(generation, authGeneration.current);
            commitSession(authenticated.user, authenticated.token, 'api');
            return authenticated.user;
          } catch (error) {
            if (error instanceof DOMException && error.name === 'AbortError') throw error;
            const apiUnavailable = error instanceof ApiRequestError && (error.status === 0 || error.status >= 500);
            if (apiUnavailable) throw new Error('Não foi possível trocar de perfil porque a API está indisponível.');
            throw error;
          }
        }

        if (!localDemoEnabled) throw new Error('O modo de demonstração local não está habilitado nesta execução.');
        assertCurrentOperation(generation, authGeneration.current);
        const found = appState.users.find((candidate) => candidate.email.toLowerCase() === normalizedEmail);
        if (!found || !found.active) throw new Error('Conta demo indisponível.');
        const generatedToken = `demo-jwt-${found.role.toLowerCase()}-${Date.now()}`;
        commitSession(found, generatedToken, 'demo');
        return found;
      },
      sessionSource,
      isRestoringSession,
      sessionExpired,
      dismissSessionExpired: () => setSessionExpired(false),
      updateSessionUser: (nextUser) => setUser(nextUser)
    }),
    [appState.users, beginSessionTransition, commitSession, demoCredentials, hydrateFromApi, isRestoringSession, registerDemoUser, sessionExpired, sessionSource, token, user]
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth() {
  const context = useContext(AuthContext);
  if (!context) throw new Error('useAuth deve ser usado dentro de AuthProvider.');
  return context;
}

export function ProtectedRoute({ children, roles }: PropsWithChildren<{ roles?: Role[] }>) {
  const { user, isRestoringSession } = useAuth();
  const { isSyncing } = useAppData();
  const location = useLocation();
  if (isRestoringSession || isSyncing) {
    return <main className="grid min-h-[100dvh] place-items-center px-4" role="status" aria-live="polite"><div className="glass-panel rounded-lg px-6 py-5 text-sm font-bold text-muted">Sincronizando dados do PlaySpace...</div></main>;
  }
  if (!user) return <Navigate to="/login" replace state={{ from: location }} />;
  if (roles && !roles.includes(user.role)) {
    return <Navigate to="/403" replace state={{ from: location, role: user.role }} />;
  }
  return <>{children}</>;
}
