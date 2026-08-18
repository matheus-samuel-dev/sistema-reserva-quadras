import { render, screen } from '@testing-library/react';
import { beforeEach, describe, expect, it } from 'vitest';
import { PaymentFlow } from '../components/PaymentFlow';
import { AppDataProvider } from '../contexts/AppDataContext';
import { initialState } from '../lib/demoData';

const renderWithPaymentSettings = (acceptPix: boolean, acceptCard: boolean) => {
  localStorage.setItem('playspace-demo-state-v3', JSON.stringify({
    version: 3,
    state: {
      ...initialState,
      settings: { ...initialState.settings, acceptPix, acceptCard, acceptCash: false }
    }
  }));
  return render(<AppDataProvider><PaymentFlow reservation={initialState.reservations[0]} onPaid={() => undefined} /></AppDataProvider>);
};

describe('formas de pagamento configuradas', () => {
  beforeEach(() => localStorage.clear());

  it('oculta PIX quando apenas cartões estão ativos', () => {
    renderWithPaymentSettings(false, true);

    expect(screen.queryByRole('radio', { name: /^PIX/i })).not.toBeInTheDocument();
    expect(screen.getByRole('radio', { name: /Cartão de Crédito/i })).toBeInTheDocument();
    expect(screen.getByRole('radio', { name: /Cartão de Débito/i })).toBeInTheDocument();
    expect(screen.queryByText('PIX demo')).not.toBeInTheDocument();
  });

  it('bloqueia o fluxo e não exibe um PIX residual quando nenhum método está ativo', () => {
    renderWithPaymentSettings(false, false);

    expect(screen.getByRole('alert')).toHaveTextContent('Nenhuma forma de pagamento online está habilitada');
    expect(screen.getByRole('button', { name: 'Pagamento indisponível' })).toBeDisabled();
    expect(screen.queryByText('PIX demo')).not.toBeInTheDocument();
  });
});
