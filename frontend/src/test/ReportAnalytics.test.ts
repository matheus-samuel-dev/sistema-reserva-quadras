import { describe, expect, it } from 'vitest';
import { buildReportAnalytics, buildSafeCsv } from '../features/admin/reportAnalytics';
import type { Court, Payment, Reservation } from '../lib/types';

const court = (id: string, name: string): Court => ({
  id,
  name,
  modality: 'Vôlei de Areia',
  description: '',
  pricePerHour: 100,
  playerCapacity: 8,
  status: 'Disponível',
  image: '',
  location: 'Arena',
  lighting: true,
  covered: false,
  rating: 5
});

const reservation = (overrides: Partial<Reservation> = {}): Reservation => ({
  id: 'reservation-1',
  code: 'PS-001',
  clientId: 'client-1',
  clientName: 'Ana Souza',
  courtId: 'court-1',
  courtName: 'Arena Central',
  modality: 'Vôlei de Areia',
  date: '2026-08-03',
  startTime: '08:00',
  endTime: '10:00',
  players: 4,
  totalValue: 200,
  status: 'Confirmada',
  paymentMethod: 'PIX',
  history: [],
  ...overrides
});

const payment = (overrides: Partial<Payment> = {}): Payment => ({
  id: 'payment-1',
  reservationId: 'reservation-1',
  reservationCode: 'PS-001',
  method: 'PIX',
  status: 'Aprovado',
  amount: 200,
  transactionCode: 'TX-001',
  paidAt: '2026-08-05T15:00:00',
  ...overrides
});

describe('analytics dos relatórios administrativos', () => {
  it('usa período, funcionamento e pagamentos liquidados para calcular os indicadores', () => {
    const result = buildReportAnalytics({
      startDate: '2026-08-03',
      endDate: '2026-08-07',
      settings: {
        hours: '08:00 - 18:00',
        openingTime: '08:00',
        closingTime: '18:00',
        operatingDays: ['MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY']
      },
      courts: [court('court-1', 'Arena Central'), court('court-2', 'Arena Sul')],
      reservations: [
        reservation(),
        reservation({ id: 'reservation-2', code: 'PS-002', date: '2026-08-04', status: 'Cancelada' }),
        reservation({ id: 'reservation-outside', code: 'PS-003', date: '2026-08-10' })
      ],
      payments: [
        payment(),
        payment({ id: 'payment-without-date', paidAt: undefined, amount: 999 }),
        payment({ id: 'payment-outside', paidAt: '2026-08-08T12:00:00', amount: 500 }),
        payment({ id: 'payment-pending', status: 'Pendente', paidAt: undefined })
      ]
    });

    expect(result.validPeriod).toBe(true);
    expect(result.operatingDateCount).toBe(5);
    expect(result.availableHoursPerCourt).toBe(50);
    expect(result.filteredReservations).toHaveLength(2);
    expect(result.occupiedReservations).toHaveLength(1);
    expect(result.cancelledReservations).toHaveLength(1);
    expect(result.approvedPayments).toHaveLength(1);
    expect(result.approvedRevenue).toBe(200);
    expect(result.pendingPayments).toHaveLength(1);
    expect(result.occupancyByCourt[0]).toMatchObject({ percent: 4, hours: 2, availableHours: 50 });
    expect(result.occupancyByCourt[1]).toMatchObject({ percent: 0, hours: 0, availableHours: 50 });
    expect(result.monthly).toHaveLength(1);
    expect(result.monthly[0]).toMatchObject({ key: '2026-08', receita: 200, reservas: 1 });
    expect(result.monthly[0].month.toLocaleLowerCase('pt-BR')).toContain('ago');
    expect(result.reservationsByModality).toEqual([{ key: 'volei de areia', name: 'Vôlei de Areia', reservas: 1 }]);
  });

  it('protege células interpretáveis como fórmulas e inclui BOM no CSV', () => {
    const csv = buildSafeCsv([
      ['Nome', 'Observação'],
      ['=HYPERLINK("https://example.test")', 'texto "com aspas"'],
      [' +SOMA(1;1)', '-10'],
      ['@comando', 'seguro']
    ]);

    expect(csv.startsWith('\uFEFF')).toBe(true);
    expect(csv).toContain('"\'=HYPERLINK(""https://example.test"")"');
    expect(csv).toContain('"\' +SOMA(1;1)"');
    expect(csv).toContain('"\'-10"');
    expect(csv).toContain('"\'@comando"');
    expect(csv).toContain('"texto ""com aspas"""');
  });
});
