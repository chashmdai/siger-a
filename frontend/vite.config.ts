import {readFileSync} from 'node:fs';
import {defineConfig} from 'vite';
import react from '@vitejs/plugin-react';
// Version visible = la de package.json (Build.ps1 exige que coincida con backend/pom.xml): una sola fuente.
// Backend del servidor de desarrollo: SIGER_DEV_BACKEND (por ejemplo una instancia aislada de pruebas); por omision, 18543.
const devBackend = process.env.SIGER_DEV_BACKEND || 'http://127.0.0.1:18543';
const version = (JSON.parse(readFileSync(new URL('./package.json', import.meta.url), 'utf8')) as {version: string}).version;
export default defineConfig({
  plugins: [react()],
  define: {__SIGER_VERSION__: JSON.stringify(version)},
  // React, las piezas comunes, el analisis y la administracion van en archivos propios que index.html carga al inicio (modulepreload), en
  // paralelo y sin carga diferida: ninguna pantalla depende de pedir un archivo despues de una actualizacion, y cada uno
  // queda bajo el aviso de 500 kB de Vite.
  build: {rolldownOptions: {output: {codeSplitting: {groups: [
    {name: 'react', priority: 30, test: /node_modules[\\/](react|react-dom|scheduler)[\\/]/},
    {name: 'base', priority: 20, test: /(node_modules[\\/]lucide-react|src[\\/](lib|components(?![\\/]charts)))[\\/]/},
    {name: 'analisis', test: /src[\\/](features[\\/](stats|reports)|components[\\/]charts)[\\/]/},
    {name: 'administracion', test: /src[\\/]features[\\/]admin[\\/]/},
  ]}}}},
  server: {host: '127.0.0.1', port: 5173, strictPort: true, proxy: {'/api': {target: devBackend, changeOrigin: false}}}
});
