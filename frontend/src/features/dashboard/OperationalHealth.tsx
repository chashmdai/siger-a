import {useEffect, useState} from 'react';
import {request} from '../../lib/api';
import {obj, text, when} from '../../lib/rows';
import {ErrorMessage, Facts, Panel, Skeleton} from '../../components/Primitives';
import {Icon} from '../../components/Icon';
import {operationalChannels} from '../admin/integrationModel';

/** Usa los mismos datos técnicos que Auditoría y operación. Los controles quedan en esa pantalla. */
export function OperationalHealth({version}: {version: number}) {
  const [channels, setChannels] = useState<ReturnType<typeof operationalChannels> | null>(null);
  const [installed, setInstalled] = useState('');
  const [error, setError] = useState('');
  useEffect(() => {
    let pending: AbortController | undefined;
    async function load() {
      pending?.abort();
      const controller = pending = new AbortController();
      const options = {signal: controller.signal};
      const [diagnostic, health] = await Promise.allSettled([request('/administration', options), request('/health', options)]);
      if (controller.signal.aborted) return;
      if (diagnostic.status === 'fulfilled') {
        setChannels(operationalChannels(obj(diagnostic.value, 'integrations')));
        setError('');
      } else {
        setChannels(null);
        setError((diagnostic.reason as Error).message);
      }
      setInstalled(health.status === 'fulfilled' ? text(health.value, 'version') : '');
    }
    void load();
    const timer = window.setInterval(() => {if (document.visibilityState === 'visible') void load();}, 60000);
    return () => {pending?.abort(); window.clearInterval(timer);};
  }, [version]);

  return <Panel icon="activity" title="Integraciones" description={installed ? `Versión instalada ${installed}` : 'Versión instalada sin confirmar'}
    actions={<a className="button sm" href="#auditoria">Auditoría y operación<Icon name="arrowRight" size={16}/></a>}>
    {error ? <ErrorMessage>{error}</ErrorMessage> : !channels ? <div role="status" aria-label="Consultando salud de las integraciones"><Skeleton lines={3}/></div>
      : channels.length === 0 ? <p className="muted">El servidor no informó el estado de las integraciones.</p>
      : <ul className="health-list">{channels.map(channel => <li key={channel.key} className="card">
        <div className="health-head"><h3>{channel.label}</h3>
          <span className={'chip' + (channel.tone ? ' chip-' + channel.tone : '')}>{channel.state}</span></div>
        {channel.shared && <p className="field-help">Los ciclos, éxitos e incidentes corresponden al servicio compartido de Microsoft Graph.</p>}
        <Facts items={[
          ['Modo', channel.shared ? channel.mode + ' compartido' : channel.mode],
          ['Último ciclo', channel.lastCycle ? when(channel.lastCycle) : 'Sin registro'],
          ['Último éxito', channel.lastSuccess ? when(channel.lastSuccess) : 'Sin registro'],
        ]}/>
        {channel.incident && <p className="health-incident"><Icon name="alert" size={16}/>{channel.incident}</p>}
        {channel.counts && <p className="field-help">{channel.counts}</p>}
      </li>)}</ul>}
  </Panel>;
}
