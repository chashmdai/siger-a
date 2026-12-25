import {useEffect, useState} from 'react';
import {Icon} from '../components/Icon';
import {SUCCESS_MS, visibleToasts} from './toastModel';
import type {ToastItem} from './toastModel';

function Toast({item, close}: {item: ToastItem; close: (id: number) => void}) {
  const [hovered, setHovered] = useState(false), [focused, setFocused] = useState(false);
  const [remaining, setRemaining] = useState(SUCCESS_MS);
  const success = item.tone === 'success', paused = hovered || focused;
  useEffect(() => {
    if (!success || paused) return;
    let last = performance.now();
    const timer = window.setInterval(() => {
      const now = performance.now(), elapsed = now - last;
      last = now;
      setRemaining(previous => Math.max(0, previous - elapsed));
    }, 100);
    return () => window.clearInterval(timer);
  }, [paused, success]);
  useEffect(() => {if (remaining === 0) close(item.id);}, [remaining, close, item.id]);

  return <div className={'toast' + (success ? '' : ' is-error')} onMouseEnter={() => setHovered(true)} onMouseLeave={() => setHovered(false)}
    onFocus={() => setFocused(true)} onBlur={event => {if (!event.currentTarget.contains(event.relatedTarget)) setFocused(false);}}>
    <Icon name={success ? 'checkCircle' : 'alert'}/>
    <div className="toast-body">
      <p>{item.message}</p>
      {item.next && <p className="toast-next">{item.next}</p>}
      {item.link && <a href={item.link.href} onClick={() => close(item.id)}>{item.link.label}</a>}
    </div>
    <button type="button" className="ghost icon-only sm" aria-label={success ? 'Cerrar confirmación' : 'Cerrar mensaje de error'}
      onClick={() => close(item.id)}><Icon name="close" size={18}/></button>
    {success && <progress aria-hidden="true" max={SUCCESS_MS} value={remaining}/>}
  </div>;
}

export function Toasts({items, close}: {items: ToastItem[]; close: (id: number) => void}) {
  const showing = visibleToasts(items);
  return <div className="toasts">
    <div className="sr-only" role="status" aria-atomic="true">{showing.filter(item => item.tone === 'success').map(item => <span key={item.id}>{item.message}{item.next ? ' ' + item.next : ''}</span>)}</div>
    <div className="sr-only" role="alert" aria-atomic="true">{showing.filter(item => item.tone === 'error').map(item => <span key={item.id}>{item.message}</span>)}</div>
    {showing.map(item => <Toast key={item.id} item={item} close={close}/>)}
  </div>;
}
