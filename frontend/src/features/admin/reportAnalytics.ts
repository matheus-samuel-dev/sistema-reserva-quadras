import type { Court, Payment, Reservation, Settings, WeekDay } from '../../lib/types';
import { aggregatePeakHours, aggregateReservationsByModality } from './dashboardAnalytics';

const WEEK_DAYS: WeekDay[] = ['SUNDAY', 'MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY', 'SATURDAY'];
const ISO_DATE_PATTERN = /^\d{4}-\d{2}-\d{2}$/;

export type ReportPeriod = {
  startDate: string;
  endDate: string;
};

export type ReportAnalyticsInput = ReportPeriod & {
  reservations: Reservation[];
  payments: Payment[];
  courts: Court[];
  settings: Pick<Settings, 'hours' | 'openingTime' | 'closingTime' | 'operatingDays'>;
};

export const toLocalIsoDate = (value: string | Date) => {
  if (typeof value === 'string' && ISO_DATE_PATTERN.test(value)) return value;
  const date = value instanceof Date ? value : new Date(value);
  if (!Number.isNaN(date.getTime())) {
    return `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}-${String(date.getDate()).padStart(2, '0')}`;
  }
  return typeof value === 'string' && ISO_DATE_PATTERN.test(value.slice(0, 10)) ? value.slice(0, 10) : '';
};

const localDate = (isoDate: string) => new Date(`${isoDate}T12:00:00`);

const isValidPeriod = ({ startDate, endDate }: ReportPeriod) => (
  ISO_DATE_PATTERN.test(startDate)
  && ISO_DATE_PATTERN.test(endDate)
  && !Number.isNaN(localDate(startDate).getTime())
  && !Number.isNaN(localDate(endDate).getTime())
  && toLocalIsoDate(localDate(startDate)) === startDate
  && toLocalIsoDate(localDate(endDate)) === endDate
  && startDate <= endDate
);

export const isDateInPeriod = (date: string, period: ReportPeriod) => (
  isValidPeriod(period) && ISO_DATE_PATTERN.test(date) && date >= period.startDate && date <= period.endDate
);

const minutesFromTime = (time: string) => {
  const [hours, minutes] = time.split(':').map(Number);
  return Number.isFinite(hours) && Number.isFinite(minutes) ? hours * 60 + minutes : Number.NaN;
};

const reservationDurationHours = (reservation: Pick<Reservation, 'startTime' | 'endTime'>) => {
  const duration = minutesFromTime(reservation.endTime) - minutesFromTime(reservation.startTime);
  return Number.isFinite(duration) && duration > 0 ? duration / 60 : 0;
};

const enumerateDates = (period: ReportPeriod) => {
  if (!isValidPeriod(period)) return [];
  const dates: string[] = [];
  const cursor = localDate(period.startDate);
  const last = localDate(period.endDate);
  while (cursor <= last) {
    dates.push(toLocalIsoDate(cursor));
    cursor.setDate(cursor.getDate() + 1);
  }
  return dates;
};

const resolveBusinessHours = (settings: ReportAnalyticsInput['settings']) => {
  const [legacyOpening = '08:00', legacyClosing = '22:00'] = settings.hours.split(' - ').map((value) => value.trim());
  const openingTime = settings.openingTime ?? legacyOpening;
  const closingTime = settings.closingTime ?? legacyClosing;
  const minutes = minutesFromTime(closingTime) - minutesFromTime(openingTime);
  return Number.isFinite(minutes) && minutes > 0 ? minutes / 60 : 0;
};

const monthKeysInPeriod = (period: ReportPeriod) => {
  if (!isValidPeriod(period)) return [];
  const cursor = localDate(`${period.startDate.slice(0, 7)}-01`);
  const last = localDate(`${period.endDate.slice(0, 7)}-01`);
  const keys: string[] = [];
  while (cursor <= last) {
    keys.push(toLocalIsoDate(cursor).slice(0, 7));
    cursor.setMonth(cursor.getMonth() + 1);
  }
  return keys;
};

export function buildReportAnalytics(input: ReportAnalyticsInput) {
  const period = { startDate: input.startDate, endDate: input.endDate };
  const filteredReservations = input.reservations.filter((reservation) => isDateInPeriod(reservation.date, period));
  const occupiedReservations = filteredReservations.filter((reservation) => reservation.status !== 'Cancelada');
  const approvedPayments = input.payments.filter((payment) => (
    payment.status === 'Aprovado'
    && Boolean(payment.paidAt)
    && isDateInPeriod(toLocalIsoDate(payment.paidAt as string), period)
  ));

  const operatingDays = new Set(input.settings.operatingDays ?? WEEK_DAYS);
  const operatingDateCount = enumerateDates(period).filter((date) => operatingDays.has(WEEK_DAYS[localDate(date).getDay()])).length;
  const availableHoursPerCourt = operatingDateCount * resolveBusinessHours(input.settings);
  const occupancyByCourt = input.courts.map((court) => {
    const occupiedHours = occupiedReservations
      .filter((reservation) => reservation.courtId === court.id)
      .reduce((sum, reservation) => sum + reservationDurationHours(reservation), 0);
    const percent = availableHoursPerCourt > 0 ? Math.min(100, Math.round((occupiedHours / availableHoursPerCourt) * 100)) : 0;
    return { court, percent, hours: occupiedHours, availableHours: availableHoursPerCourt };
  });

  const monthly = monthKeysInPeriod(period).map((key) => ({
    key,
    month: localDate(`${key}-01`).toLocaleDateString('pt-BR', { month: 'short', year: '2-digit' }).replace('.', ''),
    receita: approvedPayments
      .filter((payment) => toLocalIsoDate(payment.paidAt as string).slice(0, 7) === key)
      .reduce((sum, payment) => sum + payment.amount, 0),
    reservas: occupiedReservations.filter((reservation) => reservation.date.slice(0, 7) === key).length
  }));

  const clientTotals = occupiedReservations.reduce(
    (map, reservation) => map.set(reservation.clientName, (map.get(reservation.clientName) ?? 0) + 1),
    new Map<string, number>()
  );
  const activeClients = Array.from(clientTotals)
    .sort((a, b) => b[1] - a[1] || a[0].localeCompare(b[0], 'pt-BR'))
    .slice(0, 3)
    .map(([name, reservations]) => ({ name, reservations }));
  const averageOccupancy = occupancyByCourt.length
    ? Math.round(occupancyByCourt.reduce((sum, item) => sum + item.percent, 0) / occupancyByCourt.length)
    : 0;

  return {
    validPeriod: isValidPeriod(period),
    filteredReservations,
    occupiedReservations,
    approvedPayments,
    approvedRevenue: approvedPayments.reduce((sum, payment) => sum + payment.amount, 0),
    cancelledReservations: filteredReservations.filter((reservation) => reservation.status === 'Cancelada'),
    pendingPayments: input.payments.filter((payment) => (
      payment.status === 'Pendente'
      && filteredReservations.some((reservation) => reservation.id === payment.reservationId)
    )),
    monthly,
    occupancyByCourt,
    averageOccupancy,
    operatingDateCount,
    availableHoursPerCourt,
    peakHours: aggregatePeakHours(occupiedReservations, 3),
    activeClients,
    reservationsByModality: aggregateReservationsByModality(occupiedReservations)
  };
}

const protectSpreadsheetCell = (value: unknown) => {
  const text = String(value ?? '');
  return /^\s*[=+\-@]/.test(text) ? `'${text}` : text;
};

export function buildSafeCsv(rows: unknown[][]) {
  const body = rows
    .map((row) => row.map((cell) => `"${protectSpreadsheetCell(cell).replace(/"/g, '""')}"`).join(';'))
    .join('\r\n');
  return `\uFEFF${body}`;
}
