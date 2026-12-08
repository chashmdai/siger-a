import {useState} from 'react';
import type {FormEvent, KeyboardEvent, ReactNode} from 'react';
import * as api from '../lib/api';
import type {User} from '../lib/access';
import {firstName} from '../lib/labels';
import {Icon} from '../components/Icon';
import {ThemePicker} from '../components/ThemePicker';
import {Busy, ErrorMessage} from '../components/Primitives';
import emblem from '../assets/emblema-320.png';
import logo from '../assets/logo-defensoria.svg';
import nexbyteLogo from '../assets/nexbyte-logo.png';

/**
 * Marco de las pantallas sin sesion (0.9.4, segunda direccion): portada de expediente. Una hoja con membrete blanco
 * lleva el logotipo oficial completo de la Defensoria (manual: multicolor sobre blanco, sin deformar ni superponer) y el
 * formulario; detras, hojas translucidas en los colores del emblema se abren como un legajo. Las hojas son decorativas.
 */
function AuthFrame({children, showDeveloperCredit = false}: {children: ReactNode; showDeveloperCredit?: boolean}) {
  return <div className="auth">
    {api.environment() && <div className="environment" role="note"><span className="environment-dot" aria-hidden="true"/>{api.environment()}</div>}
    <main className="auth-stage">
      <div className="auth-dossier">
        <div className="auth-sheets" aria-hidden="true"><span/><span/><span/><span/><span/></div>
        <section className="auth-sheet" aria-labelledby="auth-title">
          <header className="auth-letterhead">
            <img src={logo} alt="Defensoría de la Niñez" width={196} height={70}/>
          </header>
          <div className="auth-sheet-body">
            <h1 id="auth-title" className="auth-title">SIGER</h1>
            <p className="auth-tagline">Gestión de comunicaciones, solicitudes, requerimientos y casos</p>
            {children}
          </div>
          <footer className="auth-legal"><Icon name="lock" size={14}/><span>Uso exclusivo del personal de la Defensoría de la Niñez. Cada acceso queda registrado.</span></footer>
        </section>
      </div>
    </main>
    <footer className="auth-foot">
      <ThemePicker variant="swatches"/>
      {showDeveloperCredit && <div className="auth-credit">
        <span lang="en">Developed by</span>
        <img src={nexbyteLogo} alt="Nexbyte" width={1254} height={1254}/>
      </div>}
    </footer>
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
function PasswordInput({id, label, value, set, autoComplete, minLength}: {id?: string; label: string; value: string; set: (v: string) => void; autoComplete: string; minLength?: number}) {
  const [visible, setVisible] = useState(false), [caps, setCaps] = useState(false);
  const capsCheck = (e: KeyboardEvent<HTMLInputElement>) => setCaps(e.getModifierState?.('CapsLock') ?? false);
  return <label>
    {label}
    <span className="input-with-action">
      <input id={id} type={visible ? 'text' : 'password'} required value={value} minLength={minLength} autoComplete={autoComplete}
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
    // Validacion propia (como en los dialogos): un mensaje claro y el foco en el dato que falta.
    if (!user.trim() || !pass) {
      setMessage(!user.trim() ? 'Escribe tu usuario para ingresar.' : 'Escribe tu clave para ingresar.');
      document.getElementById(!user.trim() ? 'login-usuario' : 'login-clave')?.focus();
      return;
    }
    setBusy(true);
    setMessage('');
    try {
      await api.session(); // token CSRF vigente antes de enviar credenciales
      await api.request('/login', {method: 'POST', headers: {'Content-Type': 'application/x-www-form-urlencoded'}, body: new URLSearchParams({username: user, password: pass})});
      setPass('');
      done();
    } catch (e) {
      const status = (e as Error & {status?: number}).status;
      setMessage(status === 401 ? 'Usuario o clave incorrectos. Revisa las mayúsculas y vuelve a intentarlo.' : (e as Error).message);
      window.setTimeout(() => document.getElementById('login-clave')?.focus(), 0);
    } finally {
      setBusy(false);
    }
  }
  return <AuthFrame showDeveloperCredit>
    <h2 className="auth-heading">Ingresar con tu cuenta</h2>
    <form onSubmit={login} className="login-form" noValidate>
      <label>Usuario
        <input id="login-usuario" autoFocus value={user} required autoComplete="username" autoCapitalize="none" spellCheck={false} onChange={e => setUser(e.target.value)}/>
      </label>
      <PasswordInput id="login-clave" label="Clave" value={pass} set={setPass} autoComplete="current-password"/>
      {message && <ErrorMessage>{message}</ErrorMessage>}
      <button className="primary block" disabled={busy}><Busy busy={busy} label="Ingresando…" idle="Ingresar"/></button>
    </form>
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
    <h2 className="auth-heading">Hola, {firstName(user.name)}</h2>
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
