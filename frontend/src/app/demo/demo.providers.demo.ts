import { APP_INITIALIZER, EnvironmentProviders, Provider } from '@angular/core';
import { HttpBackend } from '@angular/common/http';
import { DemoBackend } from './demo-backend';

/** Демо-сборка для GitHub Pages: API обслуживает DemoBackend в браузере, сервер не нужен. */
export const DEMO = true;

export const demoProviders: (Provider | EnvironmentProviders)[] = [
  { provide: HttpBackend, useClass: DemoBackend },
  {
    provide: APP_INITIALIZER,
    multi: true,
    useFactory: () => () => {
      const badge = document.createElement('a');
      badge.href = 'https://github.com/YernurAssil/bizflow-platform';
      badge.target = '_blank';
      badge.rel = 'noopener';
      badge.className = 'bf-demo-badge';
      badge.textContent = 'Демо · деректер сақталмайды / данные не сохраняются';
      badge.title = 'Демо-нұсқа: деректер тек осы беттің жадында. Толық жүйе — GitHub репозиторийінде.';
      document.body.appendChild(badge);
    }
  }
];
