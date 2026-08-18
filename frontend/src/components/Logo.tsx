import { Dumbbell } from 'lucide-react';
import { useEffect, useState } from 'react';
import { useAppData } from '../contexts/AppDataContext';

export function Logo({ compact = false, onDark = false }: { compact?: boolean; onDark?: boolean }) {
  const { state } = useAppData();
  const logoUrl = state.settings.logoUrl?.trim() ?? '';
  const [imageFailed, setImageFailed] = useState(false);

  useEffect(() => setImageFailed(false), [logoUrl]);

  return (
    <div className="flex items-center gap-3">
      {logoUrl && !imageFailed
        ? <img className="h-10 w-10 rounded-full border border-neon/30 bg-[var(--surface-2)] object-contain p-1" src={logoUrl} alt={`Logotipo ${state.settings.company}`} onError={() => setImageFailed(true)} />
        : <div className="grid h-10 w-10 place-items-center rounded-full border border-neon/30 bg-neon/10 shadow-glow"><Dumbbell className="h-5 w-5 text-neon" aria-hidden="true" /></div>}
      {!compact && (
        <div className="leading-tight">
          <p className={`text-lg font-black tracking-normal ${onDark ? 'text-white' : 'text-[var(--text)]'}`}>PlaySpace</p>
          <p className={`text-xs font-medium ${onDark ? 'text-slate-300' : 'text-muted'}`}>Reservas de Quadras</p>
        </div>
      )}
    </div>
  );
}
