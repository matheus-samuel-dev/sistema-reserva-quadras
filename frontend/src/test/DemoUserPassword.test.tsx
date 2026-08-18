import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { useState } from 'react';
import { beforeEach, describe, expect, it } from 'vitest';
import { AppDataProvider, useAppData } from '../contexts/AppDataContext';
import { AuthProvider, useAuth } from '../contexts/AuthContext';
import { initialState } from '../lib/demoData';
import type { User } from '../lib/types';

const email = 'jogadora.demo@playspace.com';
const strongPassword = 'Portfolio@2026';

function DemoUserProbe() {
  const { state, saveUser } = useAppData();
  const { user, login } = useAuth();
  const [error, setError] = useState('');
  const template = initialState.users.find((candidate) => candidate.role === 'CLIENTE')!;

  const create = async (password: string) => {
    setError('');
    try {
      await saveUser({
        ...template,
        id: '',
        name: 'Jogadora Portfólio',
        email,
        temporaryPassword: password
      } as User);
    } catch (reason) {
      setError(reason instanceof Error ? reason.message : 'Falha inesperada.');
    }
  };

  const created = state.users.find((candidate) => candidate.email === email);
  return (
    <>
      <button onClick={() => void create('senha-fraca')}>Criar com senha fraca</button>
      <button onClick={() => void create(strongPassword)}>Criar com senha forte</button>
      <button onClick={() => void login(email, strongPassword)}>Entrar como novo usuário</button>
      {error && <p role="alert">{error}</p>}
      <output data-testid="created-user">{created ? JSON.stringify(created) : 'ausente'}</output>
      <output data-testid="logged-user">{user?.email ?? 'sem-sessão'}</output>
    </>
  );
}

describe('senha provisória do usuário demo', () => {
  beforeEach(() => localStorage.clear());

  it('exige senha forte, não a incorpora ao usuário e permite autenticar com o segredo separado', async () => {
    render(<AppDataProvider><AuthProvider><DemoUserProbe /></AuthProvider></AppDataProvider>);

    fireEvent.click(screen.getByRole('button', { name: 'Criar com senha fraca' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('maiúscula, minúscula, número e símbolo');
    expect(screen.getByTestId('created-user')).toHaveTextContent('ausente');

    fireEvent.click(screen.getByRole('button', { name: 'Criar com senha forte' }));
    await waitFor(() => expect(screen.getByTestId('created-user')).toHaveTextContent(email));
    expect(screen.getByTestId('created-user')).not.toHaveTextContent('temporaryPassword');
    expect(screen.getByTestId('created-user')).not.toHaveTextContent(strongPassword);
    await waitFor(() => expect(localStorage.getItem('playspace-demo-state-v3')).toContain(email));

    fireEvent.click(screen.getByRole('button', { name: 'Entrar como novo usuário' }));
    await waitFor(() => expect(screen.getByTestId('logged-user')).toHaveTextContent(email));
  });
});
