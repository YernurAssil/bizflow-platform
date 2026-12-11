import { DOCUMENT } from '@angular/common';
import { Injectable, Pipe, PipeTransform, effect, inject, signal } from '@angular/core';
import { KK } from './i18n.kk';

export type Lang = 'ru' | 'kk';
export type ThemeMode = 'light' | 'dark';

const LANG_KEY = 'bizflow.lang';
const THEME_KEY = 'bizflow.theme';

/** Чтение и запись настроек браузера без падения, если хранилище недоступно (приватный режим, iframe). */
function load(key: string): string | null {
  try { return localStorage.getItem(key); } catch { return null; }
}
function save(key: string, value: string): void {
  try { localStorage.setItem(key, value); } catch { /* настройка просто не запомнится */ }
}

/**
 * Пользовательские настройки интерфейса: язык (русский / казахский) и тема (светлая / тёмная).
 * Значения хранятся в браузере и применяются к <html>: атрибут lang и класс dark.
 */
@Injectable({ providedIn: 'root' })
export class PreferencesService {
  private readonly doc: Document = inject(DOCUMENT);

  readonly lang = signal<Lang>(load(LANG_KEY) === 'kk' ? 'kk' : 'ru');
  readonly theme = signal<ThemeMode>(PreferencesService.initialTheme());

  constructor() {
    // применяем сразу, до первого цикла обнаружения изменений, чтобы не было «вспышки» светлой темы
    this.doc.documentElement.classList.toggle('dark', this.theme() === 'dark');
    this.doc.documentElement.lang = this.lang();
    effect(() => {
      const lang = this.lang();
      this.doc.documentElement.lang = lang;
      save(LANG_KEY, lang);
    });
    effect(() => {
      const theme = this.theme();
      this.doc.documentElement.classList.toggle('dark', theme === 'dark');
      save(THEME_KEY, theme);
    });
  }

  /**
   * Перевод строки интерфейса; без перевода в словаре возвращается исходный русский текст.
   * Метка {n} в строке заменяется значением n: так порядок слов задаёт сам перевод
   * («ROI за {n} мес.» → «{n} айдағы ROI»).
   */
  t(text: string | null | undefined, n?: string | number | null): string {
    if (!text) {
      return '';
    }
    const s = this.lang() === 'kk' ? (KK[text] ?? text) : text;
    return n === undefined || n === null ? s : s.split('{n}').join(String(n));
  }

  toggleTheme(): void {
    this.theme.update(t => (t === 'dark' ? 'light' : 'dark'));
  }

  setLang(lang: Lang): void {
    this.lang.set(lang);
  }

  private static initialTheme(): ThemeMode {
    const stored = load(THEME_KEY);
    if (stored === 'dark' || stored === 'light') {
      return stored;
    }
    try {
      return window.matchMedia?.('(prefers-color-scheme: dark)').matches ? 'dark' : 'light';
    } catch {
      return 'light';
    }
  }
}

/** {{ 'Сохранить' | t }} — перевод строки на выбранный язык интерфейса; {{ '{n} мес.' | t: 6 }} — с подстановкой числа. */
@Pipe({ name: 't', standalone: true, pure: false })
export class TranslatePipe implements PipeTransform {
  private readonly prefs = inject(PreferencesService);

  transform(text: string | null | undefined, n?: string | number | null): string {
    return this.prefs.t(text, n);
  }
}
