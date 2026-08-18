import { AlertCircle, CalendarClock, CheckCircle2, CreditCard, LoaderCircle, Users, WalletCards } from 'lucide-react';
import { useEffect, useMemo, useRef, useState } from 'react';
import { useAppData } from '../contexts/AppDataContext';
import type { PaymentMethod, Reservation, ReservationFormInput, User, WeekDay } from '../lib/types';

const dateIso = (date: Date) => {
  const year = date.getFullYear();
  const month = String(date.getMonth() + 1).padStart(2, '0');
  const day = String(date.getDate()).padStart(2, '0');
  return `${year}-${month}-${day}`;
};
const todayIso = () => dateIso(new Date());
const activeStatuses = ['Pendente', 'Confirmada', 'Em andamento'];
const weekDays: WeekDay[] = ['SUNDAY', 'MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY', 'SATURDAY'];

const currency = (value: number) => value.toLocaleString('pt-BR', { style: 'currency', currency: 'BRL' });

const minutesBetween = (start: string, end: string) => {
  const [sh, sm] = start.split(':').map(Number);
  const [eh, em] = end.split(':').map(Number);
  return eh * 60 + em - (sh * 60 + sm);
};

const minutesFromTime = (time: string) => {
  const [hours = 0, minutes = 0] = time.split(':').map(Number);
  return hours * 60 + minutes;
};

const timeFromMinutes = (minutes: number) => `${String(Math.floor(minutes / 60)).padStart(2, '0')}:${String(minutes % 60).padStart(2, '0')}`;

export function ReservationForm({ actor, onCreated, initialValues, reservation }: { actor: User; onCreated: (reservationId: string) => void; initialValues?: Partial<ReservationFormInput>; reservation?: Reservation }) {
  const { state, dataSource, createReservation, updateReservation, ensureAvailabilityRange } = useAppData();
  const openingTime = state.settings.openingTime ?? state.settings.hours.split(' - ')[0] ?? '08:00';
  const closingTime = state.settings.closingTime ?? state.settings.hours.split(' - ')[1] ?? '22:00';
  const openingMinutes = minutesFromTime(openingTime);
  const closingMinutes = minutesFromTime(closingTime);
  const slotMinutes = Math.max(15, state.settings.slotMinutes ?? 60);
  const minimumReservationMinutes = Math.max(15, state.settings.minimumReservationMinutes || slotMinutes);
  const minimumSlotDuration = Math.ceil(minimumReservationMinutes / slotMinutes) * slotMinutes;
  const maximumAdvanceDays = Math.max(1, state.settings.maximumAdvanceDays ?? 90);
  const operatingDays = state.settings.operatingDays ?? weekDays;
  const maxDate = dateIso(new Date(new Date().getFullYear(), new Date().getMonth(), new Date().getDate() + maximumAdvanceDays));
  const preferredStartMinutes = Math.max(openingMinutes, openingMinutes + Math.ceil((18 * 60 - openingMinutes) / slotMinutes) * slotMinutes);
  const defaultStartMinutes = preferredStartMinutes + minimumSlotDuration <= closingMinutes ? preferredStartMinutes : openingMinutes;
  const availableCourts = state.courts.filter((court) => court.status === 'Disponível');
  const paymentMethods: PaymentMethod[] = [
    ...(state.settings.acceptPix !== false ? ['PIX' as const] : []),
    ...(state.settings.acceptCard !== false ? ['Cartão de Crédito' as const, 'Cartão de Débito' as const] : [])
  ];
  const [form, setForm] = useState<ReservationFormInput>(() => {
    const startTime = initialValues?.startTime ?? reservation?.startTime ?? timeFromMinutes(defaultStartMinutes);
    const endTime = initialValues?.endTime ?? reservation?.endTime ?? timeFromMinutes(Math.min(minutesFromTime(startTime) + minimumSlotDuration, closingMinutes));
    return {
      clientId: reservation?.clientId ?? (actor.role === 'ADMIN' ? state.users.find((user) => user.role === 'CLIENTE' && user.active)?.id : actor.id),
      courtId: reservation?.courtId ?? availableCourts[0]?.id ?? '',
      date: reservation?.date ?? todayIso(),
      players: reservation?.players ?? 4,
      paymentMethod: paymentMethods.includes(reservation?.paymentMethod ?? 'PIX') ? reservation?.paymentMethod ?? 'PIX' : paymentMethods[0] ?? 'PIX',
      notes: reservation?.notes ?? '',
      ...initialValues,
      startTime,
      endTime
    };
  });
  const [error, setError] = useState('');
  const [submitting, setSubmitting] = useState(false);
  const [availabilityState, setAvailabilityState] = useState<'loading' | 'ready' | 'error'>(dataSource === 'api' ? 'loading' : 'ready');
  const [availabilityError, setAvailabilityError] = useState('');
  const [verifiedDate, setVerifiedDate] = useState(dataSource === 'api' ? '' : form.date);
  const [availabilityRetry, setAvailabilityRetry] = useState(0);
  const availabilityRequest = useRef(0);

  useEffect(() => {
    const requestId = ++availabilityRequest.current;

    if (dataSource !== 'api') {
      setAvailabilityState('ready');
      setAvailabilityError('');
      setVerifiedDate(form.date);
      return;
    }

    if (!/^\d{4}-\d{2}-\d{2}$/.test(form.date)) {
      setAvailabilityState('error');
      setAvailabilityError('Informe uma data válida para consultar a disponibilidade.');
      setVerifiedDate('');
      return;
    }

    setAvailabilityState('loading');
    setAvailabilityError('');
    setVerifiedDate('');

    ensureAvailabilityRange(form.date, form.date)
      .then(() => {
        if (requestId !== availabilityRequest.current) return;
        setAvailabilityState('ready');
        setVerifiedDate(form.date);
      })
      .catch((reason) => {
        if (requestId !== availabilityRequest.current) return;
        setAvailabilityState('error');
        setAvailabilityError(reason instanceof Error ? reason.message : 'Não foi possível verificar a disponibilidade deste dia.');
        setVerifiedDate('');
      });

    return () => {
      if (availabilityRequest.current === requestId) availabilityRequest.current += 1;
    };
  }, [availabilityRetry, dataSource, ensureAvailabilityRange, form.date]);

  const selectedCourt = state.courts.find((court) => court.id === form.courtId);
  const durationMinutes = minutesBetween(form.startTime, form.endTime);
  const totalValue = selectedCourt && durationMinutes > 0 ? (selectedCourt.pricePerHour * durationMinutes) / 60 : 0;

  const conflict = useMemo(
    () =>
      state.reservations.find((candidate) => {
        if (candidate.id === reservation?.id || candidate.courtId !== form.courtId || candidate.date !== form.date || !activeStatuses.includes(candidate.status)) return false;
        return form.startTime < candidate.endTime && form.endTime > candidate.startTime;
      }),
    [form.courtId, form.date, form.endTime, form.startTime, reservation?.id, state.reservations]
  );

  const validation = useMemo(() => {
    const messages: string[] = [];
    const selectedDate = /^\d{4}-\d{2}-\d{2}$/.test(form.date) ? new Date(`${form.date}T12:00:00`) : null;
    if (!form.courtId) messages.push('Selecione uma quadra disponível.');
    if (!form.clientId) messages.push('Selecione um cliente para a reserva.');
    if (durationMinutes <= 0) messages.push('O horário final deve ser maior que o inicial.');
    if (durationMinutes > 0 && durationMinutes < minimumReservationMinutes) messages.push(`A duração mínima da reserva é de ${minimumReservationMinutes} minutos.`);
    if (form.startTime < openingTime || form.endTime > closingTime) messages.push(`Reservas permitidas apenas entre ${openingTime} e ${closingTime}.`);
    if ((minutesFromTime(form.startTime) - openingMinutes) % slotMinutes !== 0) messages.push(`O horário inicial deve seguir intervalos de ${slotMinutes} minutos a partir das ${openingTime}.`);
    if ((minutesFromTime(form.endTime) - openingMinutes) % slotMinutes !== 0) messages.push(`O horário final deve seguir intervalos de ${slotMinutes} minutos a partir das ${openingTime}.`);
    if (paymentMethods.length === 0) messages.push('Nenhuma forma de pagamento online está habilitada.');
    if (!selectedDate) messages.push('Informe uma data válida.');
    if (selectedDate && !operatingDays.includes(weekDays[selectedDate.getDay()])) messages.push('A unidade não funciona no dia da semana selecionado.');
    if (form.date > maxDate) messages.push(`Reservas podem ser feitas com no máximo ${maximumAdvanceDays} dias de antecedência.`);
    if (new Date(`${form.date}T${form.startTime}:00`).getTime() < Date.now()) messages.push('Escolha um horário futuro.');
    if (selectedCourt && form.players > selectedCourt.playerCapacity) messages.push(`Capacidade máxima: ${selectedCourt.playerCapacity} jogadores.`);
    if (conflict) messages.push(`Conflito com ${conflict.code} (${conflict.startTime} - ${conflict.endTime}).`);
    return messages;
  }, [closingTime, conflict, durationMinutes, form.clientId, form.courtId, form.date, form.endTime, form.players, form.startTime, maxDate, maximumAdvanceDays, minimumReservationMinutes, openingMinutes, openingTime, operatingDays, paymentMethods.length, selectedCourt, slotMinutes]);

  const availabilityReady = dataSource !== 'api' || (availabilityState === 'ready' && verifiedDate === form.date);

  const update = (key: keyof ReservationFormInput, value: string | number) => {
    setError('');
    if (key === 'date' && dataSource === 'api') {
      setAvailabilityState('loading');
      setAvailabilityError('');
      setVerifiedDate('');
    }
    setForm((current) => ({ ...current, [key]: value }));
  };

  return (
    <form
      className="grid gap-5"
      aria-busy={dataSource === 'api' && availabilityState === 'loading'}
      onSubmit={async (event) => {
        event.preventDefault();
        if (!availabilityReady) {
          setError(availabilityError || 'Aguarde a verificação da disponibilidade antes de criar a reserva.');
          return;
        }
        if (validation.length > 0) {
          setError(validation[0]);
          return;
        }
        setSubmitting(true);
        try {
          const saved = reservation
            ? await updateReservation(reservation.id, form, actor)
            : await createReservation(form, actor);
          onCreated(saved.id);
        } catch (err) {
          setError(err instanceof Error ? err.message : 'Não foi possível criar a reserva.');
        } finally {
          setSubmitting(false);
        }
      }}
    >
      <div className="grid gap-4 md:grid-cols-2">
        {actor.role === 'ADMIN' && (
          <label className="grid gap-2 text-sm font-semibold">
            Cliente
            <select className="form-control" value={form.clientId} onChange={(event) => update('clientId', event.target.value)} aria-label="Cliente da reserva">
              {state.users.filter((user) => user.role === 'CLIENTE' && user.active).map((user) => <option key={user.id} value={user.id}>{user.name}</option>)}
            </select>
          </label>
        )}
        <label className="grid gap-2 text-sm font-semibold">
          Quadra
          <select className="form-control" value={form.courtId} onChange={(event) => update('courtId', event.target.value)} aria-invalid={!form.courtId} aria-label="Quadra da reserva">
            {availableCourts.map((court) => <option key={court.id} value={court.id}>{court.name} - {court.modality}</option>)}
          </select>
        </label>
        <label className="grid gap-2 text-sm font-semibold">
          Data
          <input className="form-control" type="date" min={todayIso()} max={maxDate} value={form.date} onChange={(event) => update('date', event.target.value)} aria-label="Data da reserva" />
          <span className="text-xs font-normal text-muted">Até {maximumAdvanceDays} dias de antecedência.</span>
        </label>
        <label className="grid gap-2 text-sm font-semibold">
          Início
          <input className="form-control" type="time" min={openingTime} max={closingTime} step={slotMinutes * 60} value={form.startTime} onChange={(event) => update('startTime', event.target.value)} aria-label="Horário inicial" />
        </label>
        <label className="grid gap-2 text-sm font-semibold">
          Fim
          <input className="form-control" type="time" min={openingTime} max={closingTime} step={slotMinutes * 60} value={form.endTime} onChange={(event) => update('endTime', event.target.value)} aria-label="Horário final" />
          <span className="text-xs font-normal text-muted">Funcionamento: {openingTime}–{closingTime}. Duração mínima: {minimumReservationMinutes} min.</span>
        </label>
        <label className="grid gap-2 text-sm font-semibold">
          Jogadores
          <input className="form-control" type="number" min={1} max={selectedCourt?.playerCapacity} value={form.players} onChange={(event) => update('players', Number(event.target.value))} aria-label="Quantidade de jogadores" />
        </label>
      </div>

      <div className="grid gap-3 md:grid-cols-3">
        {paymentMethods.map((method) => (
          <button
            key={method}
            type="button"
            className={`flex items-center gap-3 rounded-lg border p-3 text-left transition ${form.paymentMethod === method ? 'border-neon bg-neon/10' : 'border-line bg-white/[0.03] hover:border-neon/30'}`}
            onClick={() => update('paymentMethod', method)}
          >
            <CreditCard className={method === 'PIX' ? 'h-5 w-5 text-neon' : 'h-5 w-5 text-cyan'} aria-hidden="true" />
            <span>
              <strong className="block text-sm">{method}</strong>
              <span className="text-xs text-muted">{method === 'PIX' ? 'Aprovação imediata' : 'Confirmação demo'}</span>
            </span>
          </button>
        ))}
      </div>
      {paymentMethods.length === 0 && <p className="rounded-lg border border-amber/30 bg-amber/10 p-3 text-sm text-amber" role="alert">Nenhuma forma de pagamento online está habilitada. Ative PIX ou cartão nas configurações antes de criar reservas.</p>}

      <label className="grid gap-2 text-sm font-semibold">
        Observações
        <textarea className="form-control min-h-24" value={form.notes} onChange={(event) => update('notes', event.target.value)} placeholder="Ex.: reserva para treino, evento ou observação operacional" aria-label="Observações da reserva" />
      </label>

      <div className="grid gap-3 md:grid-cols-3">
        <div className="app-card p-4">
          <CalendarClock className="h-5 w-5 text-neon" aria-hidden="true" />
          <p className="mt-3 text-xs text-muted">Duração</p>
          <strong className="metric-value">{durationMinutes > 0 ? `${durationMinutes / 60}h` : '-'}</strong>
        </div>
        <div className="app-card p-4">
          <Users className="h-5 w-5 text-cyan" aria-hidden="true" />
          <p className="mt-3 text-xs text-muted">Capacidade</p>
          <strong className="metric-value">{selectedCourt ? `${form.players}/${selectedCourt.playerCapacity}` : '-'}</strong>
        </div>
        <div className="app-card p-4">
          <WalletCards className="h-5 w-5 text-amber" aria-hidden="true" />
          <p className="mt-3 text-xs text-muted">Total · {selectedCourt ? `${currency(selectedCourt.pricePerHour)}/h` : '-'}</p>
          <strong className="metric-value text-neon">{currency(totalValue)}</strong>
        </div>
      </div>

      {dataSource === 'api' && !availabilityReady && availabilityState === 'loading' && (
        <div className="flex items-center gap-2 rounded-lg border border-cyan/30 bg-cyan/10 p-3 text-sm text-cyan" role="status" aria-live="polite">
          <LoaderCircle className="h-4 w-4 animate-spin" aria-hidden="true" />
          Consultando a disponibilidade desta data…
        </div>
      )}
      {dataSource === 'api' && !availabilityReady && availabilityState === 'error' && (
        <div className="flex flex-wrap items-center justify-between gap-3 rounded-lg border border-amber/30 bg-amber/10 p-3 text-sm text-amber" role="alert">
          <span className="flex min-w-0 items-center gap-2">
            <AlertCircle className="h-4 w-4 shrink-0" aria-hidden="true" />
            <span><strong>Disponibilidade não verificada.</strong> {availabilityError}</span>
          </span>
          <button className="rounded-md border border-current px-3 py-2 text-xs font-black hover:bg-amber/10" type="button" onClick={() => setAvailabilityRetry((current) => current + 1)}>
            Tentar novamente
          </button>
        </div>
      )}
      {validation.length === 0 && availabilityReady && (
        <div className="flex items-center gap-2 rounded-lg border border-neon/30 bg-neon/10 p-3 text-sm text-neon">
          <CheckCircle2 className="h-4 w-4" aria-hidden="true" />
          Horário disponível. A reserva {reservation ? 'será atualizada' : 'será criada como pendente até o pagamento'}.
        </div>
      )}
      {(error || validation.length > 0) && (
        <div className="rounded-lg border border-amber/30 bg-amber/10 p-3 text-sm text-amber">
          {error || validation[0]}
        </div>
      )}
      <button className="neon-button rounded-lg px-5 py-3 font-black disabled:cursor-not-allowed disabled:opacity-60" disabled={submitting || validation.length > 0 || !availabilityReady} type="submit">
        {submitting ? (reservation ? 'Salvando alterações...' : 'Criando reserva...') : dataSource === 'api' && availabilityState === 'loading' ? 'Verificando horário...' : reservation ? 'Salvar alterações' : 'Criar reserva'}
      </button>
    </form>
  );
}
