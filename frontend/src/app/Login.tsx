import {useState} from 'react';
import type {FormEvent, KeyboardEvent, ReactNode} from 'react';
import * as api from '../lib/api';
import type {User} from '../lib/access';
import {firstName} from '../lib/labels';
import {Icon} from '../components/Icon';
import {ThemePicker} from '../components/ThemePicker';
import {Busy, ErrorMessage} from '../components/Primitives';
import emblem from '../assets/emblema-320.png';

/** El recorrido de un expediente, la idea central de SIGER: lo que se recibe, a quien se encarga, lo que se asume y su gestion. */
const CHAIN: [string, string, string][] = [
  ['COM', 'Comunicación', 'Lo recibido, tal como llegó'],
  ['SOL', 'Solicitud', 'El encargo a una jefatura'],
  ['REQ', 'Requerimiento', 'Lo que la Defensoría asume'],
  ['CAS', 'Caso', 'La gestión y su cierre'],
];

/** Marco de las pantallas sin sesion: campo institucional con la marca y el recorrido, y el formulario sobre papel. */
function AuthFrame({children}: {children: ReactNode}) {
  return <div className="auth">
    {api.environment() && <div className="environment" role="note"><span className="environment-dot" aria-hidden="true"/>{api.environment()}</div>}
    <div className="auth-stage">
      <section className="auth-field" aria-labelledby="auth-title">
        <div className="auth-mark">
          <span className="brand-plate"><img src={emblem} alt="Emblema de la Defensoría de la Niñez" width={64} height={63}/></span>
          <span className="auth-institution">Defensoría de la Niñez</span>
        </div>
        <div className="auth-statement">
          <h1 id="auth-title" className="auth-title">SIGER</h1>
          <p className="auth-tagline">Gestión de Comunicaciones, Solicitudes, Requerimientos y Casos</p>
        </div>
        <ol className="auth-chain" aria-label="Recorrido de un expediente en SIGER">
          {CHAIN.map(([kind, name, help]) => <li key={kind} className={'auth-chain-step step-' + kind}>
            <span className="auth-chain-code" aria-hidden="true">{kind === 'CAS' ? 'Caso' : kind}</span>
            {kind !== 'CAS' && <strong>{name}</strong>}
            <span>{help}</span>
          </li>)}
        </ol>
        <p className="auth-legal">Sistema de uso exclusivo del personal de la Defensoría de la Niñez. Cada acceso y cada decisión quedan registrados con su autor y su fundamento.</p>
      </section>
      <section className="auth-form">
        <div className="auth-form-body">{children}</div>
        <div className="auth-appearance"><ThemePicker compact/></div>
      </section>
    </div>
  </div>;
}

/** Pantalla de conexion inicial. */
export function Splash({error}: {error: string}) {
  return <div className="splash" role="status">
    <span className="brand-plate"><img src={emblem} alt="" width={56} height={55}/></span>
    <p>{error ? 'No fue posible conectar con SIGER.' : 'Conectando con SIGER…'}</p>
    {error && <ErrorMessage>{error}</ErrorMessage>}
  </div>;
}

/** Campo de clave con opcion de mostrarla y aviso de mayusculas activadas. */
function PasswordInput({label, value, set, autoComplete, minLength}: {label: string; value: string; set: (v: string) => void; autoComplete: string; minLength?: number}) {
  const [visible, setVisible] = useState(false), [caps, setCaps] = useState(false);
  const capsCheck = (e: KeyboardEvent<HTMLInputElement>) => setCaps(e.getModifierState?.('CapsLock') ?? false);
  return <label>
    {label}
    <span className="input-with-action">
      <input type={visible ? 'text' : 'password'} required value={value} minLength={minLength} autoComplete={autoComplete}
        onChange={e => set(e.target.value)} onKeyUp={capsCheck} onKeyDown={capsCheck} onBlur={() => setCaps(false)}/>
      <button type="button" className="ghost icon-only sm" aria-label={visible ? 'Ocultar clave' : 'Mostrar clave'} aria-pressed={visible} onClick={() => setVisible(v => !v)}>
        <Icon name={visible ? 'eyeOff' : 'eye'} size={18}/>
      </button>
    </span>
    {caps && <small className="caps-warning" role="status"><Icon name="alert" size={14}/> Mayúsculas activadas</small>}
  </label>;
}

export function Login({error, done}: {error: string; done: () => void}) {
  const [user, setUser] = useState(''), [pass, setPass] = useState(''), [message, setMessage] = useState(error), [busy, setBusy] = useState(false);
  async function login(e: FormEvent) {
    e.preventDefault();
    setBusy(true);
    setMessage('');
    try {
      await api.session(); // token CSRF vigente antes de enviar credenciales
      await api.request('/login', {method: 'POST', headers: {'Content-Type': 'application/x-www-form-urlencoded'}, body: new URLSearchParams({username: user, password: pass})});
      setPass('');
      done();
    } catch (e) {
      setMessage((e as Error).message);
    } finally {
      setBusy(false);
    }
  }
  return <AuthFrame>
    <h2>Ingresar</h2>
    <p className="auth-lead">Con tu cuenta individual. Lo que ves y lo que puedes registrar depende de tus funciones vigentes.</p>
    <form onSubmit={login} className="login-form">
      <label>Usuario
        <input value={user} required autoComplete="username" autoCapitalize="none" spellCheck={false} onChange={e => setUser(e.target.value)}/>
      </label>
      <PasswordInput label="Clave" value={pass} set={setPass} autoComplete="current-password"/>
      {message && <ErrorMessage>{message}</ErrorMessage>}
      <button className="primary block" disabled={busy}><Busy busy={busy} label="Ingresando…" idle="Ingresar"/></button>
    </form>
    <p className="auth-note"><Icon name="lock" size={16}/><span>La primera clave de cada cuenta es aleatoria y está en el archivo privado <code>bootstrap-usuarios.csv</code> del directorio de datos; al usarla, SIGER pide reemplazarla. No existe una clave universal.</span></p>
  </AuthFrame>;
}

/** Cambio obligatorio de la clave temporal; al guardar, el servidor cierra la sesion. */
export function PasswordChange({user, done}: {user: User; done: () => void}) {
  const [current, setCurrent] = useState(''), [pass, setPass] = useState(''), [confirm, setConfirm] = useState(''), [error, setError] = useState(''), [busy, setBusy] = useState(false);
  const bytes = new TextEncoder().encode(pass).length;
  const checks: [boolean, string][] = [[pass.length >= 14, 'Al menos 14 caracteres'], [bytes > 0 && bytes <= 72, 'Máximo 72 bytes (los caracteres con tilde ocupan más)'], [pass !== '' && pass === confirm, 'Ambas claves nuevas coinciden']];
  async function submit(e: FormEvent) {
    e.preventDefault();
    if (pass !== confirm) {setError('Las claves nuevas no coinciden.'); return;}
    setBusy(true);
    try {
      await api.postJson('/password', {current, password: pass});
      done();
    } catch (e) {
      setError((e as Error).message);
    } finally {
      setBusy(false);
    }
  }
  return <AuthFrame>
    <h2>Hola, {firstName(user.name)}</h2>
    <p className="auth-lead">Antes de continuar, reemplaza tu clave temporal por una personal. Al guardarla volverás a ingresar.</p>
    <form onSubmit={submit} className="login-form">
      <PasswordInput label="Clave temporal" value={current} set={setCurrent} autoComplete="current-password"/>
      <PasswordInput label="Clave nueva" value={pass} set={setPass} autoComplete="new-password" minLength={14}/>
      <PasswordInput label="Repetir clave nueva" value={confirm} set={setConfirm} autoComplete="new-password"/>
      <ul className="password-checks" aria-label="Requisitos de la clave">
        {checks.map(([ok, label]) => <li key={label} className={ok ? 'ok' : ''}><Icon name={ok ? 'checkCircle' : 'clock'} size={16}/>{label}<span className="sr-only">{ok ? ': cumplido' : ': pendiente'}</span></li>)}
      </ul>
      {error && <ErrorMessage>{error}</ErrorMessage>}
      <button className="primary block" disabled={busy}><Busy busy={busy} label="Guardando…" idle="Guardar y volver a ingresar"/></button>
    </form>
  </AuthFrame>;
}
