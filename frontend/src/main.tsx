import {createRoot} from 'react-dom/client';
import App from './App';
import {applyStoredTheme} from './lib/theme';
import './styles/tokens.css';
import './styles/themes.css';
import './styles/base.css';
import './styles/layout.css';
import './styles/components.css';
import './styles/screens.css';
import './styles/expression.css';
// El tema se aplica antes del primer render: ninguna pantalla aparece un instante con otro tema.
applyStoredTheme();
createRoot(document.getElementById('root')!).render(<App/>);
