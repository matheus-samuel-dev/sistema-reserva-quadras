import { Bell, CalendarCheck, CheckCheck, CreditCard, LoaderCircle, Sparkles, Trash2, Volleyball } from 'lucide-react';
import type { LucideIcon } from 'lucide-react';
import { useEffect, useId, useRef, useState } from 'react';
import { useAppData } from '../contexts/AppDataContext';
import type { User } from '../lib/types';

const typeIcons: Record<string, LucideIcon> = {
  Reserva: CalendarCheck,
  Pagamento: CreditCard,
  Quadra: Volleyball,
  Lembrete: Bell,
  Gamificação: Sparkles,
  Recomendação: Sparkles
};

const relativeTime = (iso: string) => {
  const diff = Math.max(0, Date.now() - new Date(iso).getTime());
  const minutes = Math.floor(diff / 60_000);
  if (minutes < 1) return 'agora';
  if (minutes < 60) return `${minutes}min`;
  const hours = Math.floor(minutes / 60);
  if (hours < 24) return `${hours}h`;
  return `${Math.floor(hours / 24)}d`;
};

export function NotificationBell({ user, onNavigate }: { user: User; onNavigate?: (path: string) => void }) {
  const { state, markNotificationRead, markAllNotificationsRead, clearNotifications } = useAppData();
  const [open, setOpen] = useState(false);
  const [markingAll, setMarkingAll] = useState(false);
  const [error, setError] = useState('');
  const containerRef = useRef<HTMLDivElement>(null);
  const panelId = `notifications-${useId().replace(/:/g, '')}`;
  const list = state.notifications[user.id] ?? [];
  const unread = list.filter((item) => !item.read).length;

  const notificationTarget = (type: string) => {
    const key = type.normalize('NFD').replace(/[\u0300-\u036f]/g, '').toUpperCase();
    const base = user.role === 'ADMIN' ? '/admin' : '/app';
    if (key.includes('PAGAMENTO')) return `${base}/pagamentos`;
    if (key.includes('CAMPEONATO')) return `${base}/campeonatos`;
    if (key.includes('PARCEIRO')) return user.role === 'CLIENTE' ? '/app/parceiros' : '/admin/comunidade';
    if (key.includes('COMUNIDADE') || key.includes('COMENTARIO')) return `${base}/comunidade`;
    if (key.includes('RESERVA') || key.includes('LEMBRETE')) return `${base}/reservas`;
    if (key.includes('GAMIFICACAO') || key.includes('CONQUISTA')) return user.role === 'CLIENTE' ? '/app/ranking' : '/admin';
    return base;
  };

  useEffect(() => {
    if (!open) return;
    const closeOnOutsideInteraction = (event: MouseEvent) => {
      if (!containerRef.current?.contains(event.target as Node)) setOpen(false);
    };
    const closeOnEscape = (event: KeyboardEvent) => {
      if (event.key === 'Escape') setOpen(false);
    };
    document.addEventListener('mousedown', closeOnOutsideInteraction);
    document.addEventListener('keydown', closeOnEscape);
    return () => {
      document.removeEventListener('mousedown', closeOnOutsideInteraction);
      document.removeEventListener('keydown', closeOnEscape);
    };
  }, [open]);

  return (
    <div className="relative" ref={containerRef}>
      <button
        className="ghost-button relative rounded-lg p-2"
        onClick={() => setOpen((value) => !value)}
        aria-label={unread > 0 ? `Notificações, ${unread} não lidas` : 'Notificações, nenhuma não lida'}
        aria-expanded={open}
        aria-controls={panelId}
        aria-haspopup="true"
      >
        <Bell className="h-5 w-5" aria-hidden="true" />
        {unread > 0 && <span aria-hidden="true" className="absolute -right-1 -top-1 grid h-5 min-w-5 place-items-center rounded-full bg-rose-500 px-1 text-[10px] font-black text-white">{unread}</span>}
      </button>
      {open && (
        <div id={panelId} role="region" aria-label="Central de notificações" className="glass-panel animate-enter absolute right-0 top-12 z-40 w-[min(92vw,420px)] rounded-lg p-3">
          <div className="mb-3 flex items-center justify-between gap-3">
            <div>
              <strong>Notificações</strong>
              <p className="text-xs text-muted">{unread > 0 ? `${unread} não lidas` : 'Tudo em dia'}</p>
            </div>
            <div className="flex gap-2">
              {unread > 0 && (
                <button className="ghost-button rounded-lg p-2 disabled:opacity-60" disabled={markingAll} onClick={async () => { setError(''); setMarkingAll(true); try { await markAllNotificationsRead(user.id); } catch (reason) { setError(reason instanceof Error ? reason.message : 'Não foi possível atualizar as notificações.'); } finally { setMarkingAll(false); } }} aria-label="Marcar todas como lidas">
                  {markingAll ? <LoaderCircle className="h-4 w-4 animate-spin" aria-hidden="true" /> : <CheckCheck className="h-4 w-4" aria-hidden="true" />}
                </button>
              )}
              <button className="ghost-button rounded-lg p-2" onClick={() => clearNotifications(user.id)} aria-label="Limpar notificações">
                <Trash2 className="h-4 w-4" aria-hidden="true" />
              </button>
            </div>
          </div>
          {error && <p className="mb-3 rounded-lg border border-rose-400/30 bg-rose-400/10 px-3 py-2 text-xs text-[var(--danger)]" role="alert">{error}</p>}
          <div className="max-h-96 space-y-2 overflow-auto pr-1 scrollbar-thin">
            {list.length === 0 && <p className="rounded-lg border border-line p-4 text-sm text-muted">Nenhuma notificação no momento.</p>}
            {list.map((item) => {
              const Icon = typeIcons[item.type] ?? Bell;
              return (
                <button
                  key={item.id}
                  className={`w-full rounded-lg border p-3 text-left transition hover:border-neon/40 hover:bg-white/[0.04] ${item.read ? 'border-line bg-white/[0.02]' : 'border-neon/20 bg-neon/10'}`}
                  onClick={() => {
                    markNotificationRead(item.id, user.id);
                    setOpen(false);
                    onNavigate?.(notificationTarget(item.type));
                  }}
                >
                  <div className="flex items-start gap-3">
                    <div className={`grid h-9 w-9 shrink-0 place-items-center rounded-lg border ${item.read ? 'border-line bg-white/5 text-muted' : 'border-neon/25 bg-neon/10 text-neon'}`}>
                      <Icon className="h-4 w-4" aria-hidden="true" />
                    </div>
                    <div className="min-w-0 flex-1">
                      <div className="flex items-start justify-between gap-3">
                        <p className="text-sm font-bold">{item.title}</p>
                        <span className="shrink-0 text-[11px] font-semibold text-muted">{relativeTime(item.createdAt)}</span>
                      </div>
                      <p className="mt-1 text-xs leading-5 text-muted">{item.message}</p>
                      <span className="mt-2 inline-flex rounded-full border border-line px-2 py-0.5 text-[11px] font-semibold text-muted">{item.type}</span>
                    </div>
                  </div>
                </button>
              );
            })}
          </div>
        </div>
      )}
    </div>
  );
}
