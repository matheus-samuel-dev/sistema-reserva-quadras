import { afterEach, describe, expect, it, vi } from 'vitest';
import {
  askAiWithApi,
  fetchAvailabilityRangeWithApi,
  fetchCoreData,
  likePostWithApi,
  markAllNotificationsWithApi,
  mapApiReservation,
  setApiModalityCatalog,
  updateReservationWithApi
} from '../lib/api';

const jsonResponse = (payload: unknown) => ({
  ok: true,
  status: 200,
  headers: { get: (name: string) => name.toLowerCase() === 'content-type' ? 'application/json' : null },
  json: async () => payload,
  text: async () => JSON.stringify(payload)
}) as Response;

const legacyModalities = [
  { id: 1, code: 'BEACH_TENNIS', name: 'Beach Tennis', active: true, defaultPrice: 120 },
  { id: 2, code: 'FUTEVOLEI', name: 'Futevôlei', active: true, defaultPrice: 110 },
  { id: 3, code: 'SOCIETY', name: 'Society', active: true, defaultPrice: 180 },
  { id: 4, code: 'TENIS', name: 'Tênis', active: true, defaultPrice: 115 },
  { id: 5, code: 'VOLEI', name: 'Vôlei', active: true, defaultPrice: 95 },
  { id: 6, code: 'BASQUETE', name: 'Basquete', active: true, defaultPrice: 90 }
];

describe('integracao da disponibilidade da agenda', () => {
  afterEach(() => {
    setApiModalityCatalog([]);
    vi.unstubAllGlobals();
  });

  it('mescla slots ocupados sem duplicar reservas proprias ou expor dados privados', async () => {
    const fetchMock = vi.fn(async (input: string | URL | Request, _init?: RequestInit) => {
      const url = String(input);

      if (url.endsWith('/modalities?includeInactive=true')) return jsonResponse(legacyModalities);

      if (url.endsWith('/courts')) {
        return jsonResponse([{
          id: 10,
          name: 'Quadra Central',
          modality: 'TENIS',
          status: 'DISPONIVEL',
          pricePerHour: 100,
          playerCapacity: 4
        }]);
      }

      if (url.endsWith('/reservations/my')) {
        return jsonResponse([{
          id: 41,
          code: 'RES-0041',
          client: { id: 7, name: 'Cliente atual', email: 'cliente@teste.com', role: 'CLIENTE', active: true },
          court: { id: 10, name: 'Quadra Central', modality: 'TENIS' },
          modality: 'TENIS',
          date: '2026-07-20',
          startTime: '10:00:00',
          endTime: '11:00:00',
          status: 'CONFIRMADA',
          totalValue: 100
        }]);
      }

      if (/\/reservations\/availability\?start=\d{4}-\d{2}-\d{2}&end=\d{4}-\d{2}-\d{2}$/.test(url)) {
        return jsonResponse([
          { id: 41, courtId: 10, date: '2026-07-20', startTime: '10:00:00', endTime: '11:00:00', status: 'CONFIRMADA' },
          {
            id: 42,
            courtId: 10,
            date: '2026-07-20',
            startTime: '11:00:00',
            endTime: '12:00:00',
            status: 'PENDENTE',
            client: { name: 'Pessoa secreta', email: 'segredo@teste.com' },
            totalValue: 999,
            notes: 'Informacao privada'
          },
          { id: 43, courtId: 10, date: '2026-07-20', startTime: '12:00:00', endTime: '13:00:00', status: 'CANCELADA' }
        ]);
      }

      if (url.endsWith('/payments/my') || url.endsWith('/notifications')) return jsonResponse([]);
      if (url.endsWith('/settings/public')) return jsonResponse({ company: 'PlaySpace Club', openingTime: '08:00', closingTime: '22:00', operatingDays: ['MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY', 'SATURDAY', 'SUNDAY'], minimumReservationMinutes: 60, maximumAdvanceDays: 90, slotMinutes: 60, acceptPix: true, acceptCard: true });
      if (url.endsWith('/community/posts?size=50') || url.endsWith('/championships?size=50') || url.includes('/partner-interests?') || url.endsWith('/championships/enrollments/my?size=100') || url.endsWith('/partners?size=50')) return jsonResponse({ content: [] });
      if (url.endsWith('/partners/profiles/me')) return jsonResponse({});
      if (url.endsWith('/profile/preferences')) return jsonResponse({});
      if (url.endsWith('/community/partners') || url.endsWith('/community/achievements/my') || url.endsWith('/community/reviews') || url.endsWith('/community/ranking')) return jsonResponse([]);
      throw new Error(`Rota inesperada no teste: ${url}`);
    });
    vi.stubGlobal('fetch', fetchMock);

    const data = await fetchCoreData('token-cliente', 'CLIENTE');

    expect(data.reservations).toHaveLength(2);
    expect(data.reservations[0]).toMatchObject({ id: '41', code: 'RES-0041', clientId: '7' });
    expect(data.reservations[1]).toMatchObject({
      id: 'occupied-42',
      code: 'Horário ocupado',
      clientId: 'private-occupied-slot',
      clientName: 'Reservado',
      courtId: '10',
      courtName: 'Quadra Central',
      modality: 'Tênis',
      players: 0,
      totalValue: 0,
      notes: undefined,
      history: ['Horário indisponível']
    });
    expect(JSON.stringify(data.reservations)).not.toContain('Pessoa secreta');
    expect(JSON.stringify(data.reservations)).not.toContain('segredo@teste.com');
    expect(JSON.stringify(data.reservations)).not.toContain('Informacao privada');
  });

  it('consulta exatamente o novo intervalo solicitado pela navegação', async () => {
    const fetchMock = vi.fn(async (_input: string | URL | Request, _init?: RequestInit) => jsonResponse([]));
    vi.stubGlobal('fetch', fetchMock);

    await expect(fetchAvailabilityRangeWithApi('2027-01-04', '2027-01-10', 'token-cliente')).resolves.toEqual([]);

    expect(fetchMock).toHaveBeenCalledOnce();
    expect(String(fetchMock.mock.calls[0][0]).endsWith('/reservations/availability?start=2027-01-04&end=2027-01-10')).toBe(true);
    expect((fetchMock.mock.calls[0][1]?.headers as Record<string, string>).Authorization).toBe('Bearer token-cliente');
  });
});

describe('normalização de modalidades da API', () => {
  it('preserva modalidades futuras em vez de convertê-las para Beach Tennis', () => {
    setApiModalityCatalog([
      ...legacyModalities,
      { id: 7, code: 'VOLEI_DE_AREIA', name: 'Vôlei de Areia', active: true, defaultPrice: 130 },
      { id: 8, code: 'PICKLEBALL', name: 'Pickleball', active: true, defaultPrice: 100 }
    ]);
    const base = {
      id: 99,
      code: 'RES-0099',
      client: { id: 7, name: 'Cliente', email: 'cliente@teste.com', role: 'CLIENTE', active: true },
      court: { id: 12, name: 'Arena de Areia', modality: 'VOLEI_DE_AREIA' },
      modality: 'VOLEI_DE_AREIA',
      date: '2026-07-20',
      startTime: '18:00:00',
      endTime: '19:00:00',
      status: 'CONFIRMADA',
      totalValue: 120
    } as Parameters<typeof mapApiReservation>[0];

    expect(mapApiReservation(base).modality).toBe('Vôlei de Areia');
    expect(mapApiReservation({ ...base, modality: 'PICKLEBALL' }).modality).toBe('Pickleball');
  });
});

describe('integracao dos modulos API-first', () => {
  afterEach(() => {
    setApiModalityCatalog([]);
    vi.unstubAllGlobals();
  });

  it('mapeia comunidade, conquistas, avaliacoes, ranking e configuracoes do backend', async () => {
    const fetchMock = vi.fn(async (input: string | URL | Request, _init?: RequestInit) => {
      const url = String(input);
      if (url.endsWith('/modalities?includeInactive=true')) return jsonResponse(legacyModalities);
      if (url.endsWith('/courts') || url.endsWith('/reservations') || url.endsWith('/payments') || url.endsWith('/notifications') || url.endsWith('/users')) {
        return jsonResponse([]);
      }
      if (url.endsWith('/community/posts?size=50')) return jsonResponse({ content: [{
        id: 1,
        authorId: 9,
        authorName: 'Ana',
        avatarUrl: 'https://cdn.test/ana.jpg',
        content: 'venceu uma partida.',
        type: 'Conquista',
        likes: 7,
        comments: 2,
        createdAt: '2026-07-12T10:00:00Z'
      }] });
      if (url.endsWith('/community/partners')) return jsonResponse([{
        id: 2,
        playerId: 9,
        playerName: 'Ana',
        avatarUrl: 'https://cdn.test/ana.jpg',
        modality: 'FUTEVOLEI',
        level: 'Avançado',
        city: 'Santos',
        availability: 'Sábados',
        notes: 'Treino competitivo',
        createdAt: '2026-07-12T10:00:00Z'
      }]);
      if (url.endsWith('/championships?size=50')) return jsonResponse({ content: [{
        id: 3,
        name: 'Open',
        modality: 'TENIS',
        startDate: '2026-08-01',
        categories: 'Duplas',
        prize: 'Troféu',
        status: 'Inscricoes abertas',
        regulation: 'Mata-mata',
        bracket: ['Quartas', 'Final'],
        createdAt: '2026-07-12T10:00:00Z'
      }] });
      if (url.endsWith('/community/achievements/my')) return jsonResponse([{
        id: 4,
        icon: 'Medal',
        title: 'Primeira reserva',
        description: 'Reserve uma quadra',
        progress: 1,
        targetValue: 1,
        percentComplete: 100,
        unlockedAt: '2026-07-01',
        createdAt: '2026-07-01T10:00:00Z'
      }]);
      if (url.endsWith('/community/reviews')) return jsonResponse([{
        id: 5,
        userName: 'Ana',
        avatarUrl: 'https://cdn.test/ana.jpg',
        courtName: 'Central',
        ratings: { cleaning: 5, lighting: 4, organization: 5, service: 4, courtQuality: 5 },
        average: 4.6,
        comment: 'Excelente',
        createdAt: '2026-07-12T10:00:00Z'
      }]);
      if (url.endsWith('/community/ranking')) return jsonResponse([{
        id: 9,
        name: 'Ana',
        city: 'Santos',
        favoriteModality: 'FUTEVOLEI',
        reservations: 12,
        hours: 18.5,
        attendanceRate: 96
      }]);
      if (url.endsWith('/profile/preferences')) return jsonResponse({});
      if (url.endsWith('/settings')) return jsonResponse({
        company: 'PlaySpace Club',
        hours: '08:00 - 22:00',
        cancelationRuleHours: 2,
        minimumReservationMinutes: 60,
        modalities: ['Beach Tennis', 'Futevolei', 'Society', 'Tenis', 'Volei', 'Basquete'],
        defaultPrices: { 'Beach Tennis': 120, Futevolei: 110, Society: 180, Tenis: 115, Volei: 95, Basquete: 90 }
      });
      if (url.endsWith('/dashboard/admin')) return jsonResponse({
        activity: [{ id: 91, actor: 'Operador real', action: 'Atualizou uma quadra', category: 'QUADRA', createdAt: '2026-07-12T11:00:00Z' }]
      });
      throw new Error(`Rota inesperada no teste: ${url}`);
    });
    vi.stubGlobal('fetch', fetchMock);

    const data = await fetchCoreData('token-admin', 'ADMIN');

    expect(data.posts?.[0]).toMatchObject({ id: '1', authorId: '9', avatarUrl: 'https://cdn.test/ana.jpg', likes: 7 });
    expect(data.partnerAds?.[0]).toMatchObject({ id: '2', playerId: '9', modality: 'Futevôlei' });
    expect(data.championships?.[0]).toMatchObject({ id: '3', modality: 'Tênis', bracket: ['Quartas', 'Final'] });
    expect(data.achievements?.[0]).toMatchObject({ id: '4', target: 1, percent: 100 });
    expect(data.reviews?.[0]).toMatchObject({ cleaning: 5, courtQuality: 5, average: 4.6 });
    expect(data.ranking?.[0]).toMatchObject({ id: '9', favoriteModality: 'Futevôlei', hours: 18.5 });
    expect(data.settings).toMatchObject({
      modalities: ['Beach Tennis', 'Futevôlei', 'Society', 'Tênis', 'Vôlei', 'Basquete'],
      defaultPrices: { 'Futevôlei': 110, 'Tênis': 115, 'Vôlei': 95 }
    });
    expect(data.activities).toEqual([{
      id: '91',
      actor: 'Operador real',
      action: 'Atualizou uma quadra',
      category: 'QUADRA',
      createdAt: '2026-07-12T11:00:00Z'
    }]);
  });

  it('usa as respostas do servidor para curtir e consultar o assistente', async () => {
    const fetchMock = vi.fn(async (input: string | URL | Request, _init?: RequestInit) => {
      const url = String(input);
      if (url.endsWith('/community/feed/11/like')) return jsonResponse({
        id: 11,
        authorId: 9,
        authorName: 'Ana',
        content: 'jogou hoje.',
        type: 'Reserva',
        likes: 21,
        comments: 3,
        createdAt: '2026-07-12T10:00:00Z'
      });
      if (url.endsWith('/ai/ask')) return jsonResponse({ assistant: 'PlaySpace AI', answer: 'Seu melhor horário é 19:00.' });
      throw new Error(`Rota inesperada no teste: ${url}`);
    });
    vi.stubGlobal('fetch', fetchMock);

    await expect(likePostWithApi('11', 'token-cliente')).resolves.toMatchObject({ id: '11', likes: 21 });
    await expect(askAiWithApi('Qual meu melhor horário?', 'token-cliente')).resolves.toBe('Seu melhor horário é 19:00.');

    const requests = fetchMock.mock.calls.map(([input, init]) => ({ url: String(input), init: init ?? {} }));
    expect(requests).toHaveLength(2);
    expect(requests.every(({ init }) => init.headers && (init.headers as Record<string, string>).Authorization === 'Bearer token-cliente')).toBe(true);
    expect(requests[1].init.body).toBe(JSON.stringify({ question: 'Qual meu melhor horario?' }));
  });

  it('falha a hidratação inteira quando um módulo conectado não responde', async () => {
    const fetchMock = vi.fn(async (input: string | URL | Request) => {
      const url = String(input);
      if (url.endsWith('/community/reviews')) throw new Error('módulo indisponível');
      if (url.endsWith('/community/posts?size=50') || url.endsWith('/championships?size=50')) return jsonResponse({ content: [] });
      if (url.endsWith('/profile/preferences')) return jsonResponse({});
      return jsonResponse([]);
    });
    vi.stubGlobal('fetch', fetchMock);

    await expect(fetchCoreData('token-admin', 'ADMIN')).rejects.toThrow('Não foi possível conectar à API do PlaySpace.');
  });

  it('edita uma reserva via PUT e marca todas as notificações com uma única requisição', async () => {
    const updatedReservation = {
      id: 41,
      code: 'RES-0041',
      client: { id: 7, name: 'Cliente atual', email: 'cliente@teste.com', role: 'CLIENTE', active: true },
      court: { id: 10, name: 'Quadra Central', modality: 'TENIS' },
      modality: 'TENIS',
      date: '2026-09-20',
      startTime: '19:00:00',
      endTime: '20:30:00',
      status: 'PENDENTE',
      players: 2,
      paymentMethod: 'PIX',
      totalValue: 150,
      notes: 'Treino técnico'
    };
    const fetchMock = vi.fn(async (input: string | URL | Request, _init?: RequestInit) => {
      const url = String(input);
      if (url.endsWith('/reservations/41')) return jsonResponse(updatedReservation);
      if (url.endsWith('/notifications/read-all')) return jsonResponse({ updatedCount: 3 });
      throw new Error(`Rota inesperada no teste: ${url}`);
    });
    vi.stubGlobal('fetch', fetchMock);

    const saved = await updateReservationWithApi('41', {
      clientId: '7', courtId: '10', date: '2026-09-20', startTime: '19:00', endTime: '20:30', players: 2, paymentMethod: 'PIX', notes: 'Treino técnico'
    }, 'token-admin');
    await markAllNotificationsWithApi('token-admin');

    expect(saved).toMatchObject({ id: '41', startTime: '19:00', endTime: '20:30', status: 'Pendente' });
    expect(fetchMock).toHaveBeenCalledTimes(2);
    expect(fetchMock.mock.calls[0][1]).toMatchObject({ method: 'PUT', body: JSON.stringify({ clientId: 7, courtId: 10, date: '2026-09-20', startTime: '19:00', endTime: '20:30', players: 2, paymentMethod: 'PIX', notes: 'Treino técnico' }) });
    expect(fetchMock.mock.calls[1][1]).toMatchObject({ method: 'PUT' });
  });
});
